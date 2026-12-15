package com.niyamsaathi.orchestrator.session;

import static com.niyamsaathi.orchestrator.TestData.verifiedGoldenProfiles;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.DatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.Yaml;

@DatabaseTest
class SessionApiTest {

    @Autowired
    TestRestTemplate http;

    @Autowired
    JdbcClient database;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping endpoints;

    String session;

    @BeforeEach
    void startSession() {
        var response = http.postForEntity("/sessions", Map.of("language", "hinglish"), JsonNode.class);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        session = "/sessions/" + response.getBody().get("id").textValue();
    }

    @Test
    void newSessionIsEmpty() {
        JsonNode body = http.getForObject(session, JsonNode.class);

        assertThat(body.get("state").textValue()).isEqualTo("INTAKE");
        assertThat(body.at("/profile/annual_turnover/status").textValue()).isEqualTo("missing");
        assertThat(nextQuestion().get("field").textValue()).isEqualTo("activities");
    }

    @Test
    void organizerFactsAreProvidedAndThenReadBack() {
        JsonNode body = upload(Map.of("activities", List.of("retail"), "annual_turnover", 1_000_000)).getBody();

        assertThat(body.get("state").textValue()).isEqualTo("CLARIFY");
        assertThat(body.at("/profile/activities/source").textValue()).isEqualTo("organizer");
        assertThat(body.at("/profile/activities/status").textValue()).isEqualTo("provided");
        assertThat(nextQuestion().get("field").textValue()).isEqualTo("activities");
        assertThat(nextQuestion().get("kind").textValue()).isEqualTo("confirm");
        assertThat(nextQuestion().at("/value/0").textValue()).isEqualTo("retail");

        setFact("activities", List.of("retail"), true);
        assertThat(nextQuestion().get("field").textValue()).isEqualTo("has_existing_fssai_licence");
        assertThat(nextQuestion().get("kind").textValue()).isEqualTo("ask");
    }

    @Test
    void oneWrongFactRejectsTheWholeOrganizerProfile() {
        var response = upload(Map.of("activities", List.of("retail"), "annual_turnover", "a lot"));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().get("message").textValue()).startsWith("annual_turnover").doesNotContain("a lot");
        assertThat(http.getForObject(session, JsonNode.class).at("/profile/activities/status").textValue()).isEqualTo("missing");
        assertThat(upload(Map.of("pathway", "REGISTRATION")).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void conflictKeepsBothValuesAndConfirmingSettlesIt() {
        upload(Map.of("annual_turnover", 17_000_000));

        JsonNode conflict = setFact("annual_turnover", 14_000_000, false).getBody().at("/profile/annual_turnover");
        assertThat(conflict.get("status").textValue()).isEqualTo("conflicting");
        assertThat(conflict.get("value").isNull()).isTrue();
        assertThat(conflict.get("claims").findValuesAsText("value")).containsExactly("17000000", "14000000");
        assertThat(http.getForObject(session, JsonNode.class).at("/profile/annual_turnover")).isEqualTo(conflict);

        JsonNode settled = setFact("annual_turnover", 17_000_000, true).getBody().at("/profile/annual_turnover");
        assertThat(settled.get("status").textValue()).isEqualTo("verified");
        assertThat(settled.get("value").longValue()).isEqualTo(17_000_000);
        assertThat(settled.get("source").textValue()).isEqualTo("user_confirmed");
    }

    @Test
    void everyChangeIsInTheHistoryWithItsReason() {
        setFact("annual_turnover", 12_000_000, true);
        setFact("annual_turnover", 12_000_000, true); // nothing new
        put("annual_turnover", Map.of("value", 18_000_000, "confirmed", true,
                "reason", "Online orders were left out. PAN AAAAA0000A"));

        var history = database.sql("""
                SELECT concat_ws(' | ', old_value, new_value, reason) FROM fact_history
                WHERE session_id = ? AND field_name = 'annual_turnover' ORDER BY id""")
                .param(UUID.fromString(session.substring("/sessions/".length()))).query(String.class).list();
        assertThat(history).containsExactly("12000000 | Confirmed by the user",
                "12000000 | 18000000 | Online orders were left out. PAN [ID removed]");
    }

    @Test
    void answeringEveryQuestionOfAGoldenProfileEndsWithNothingToAsk() {
        JsonNode facts = golden("01").get("facts");

        assertThat(answerEveryQuestion(facts)).isEqualTo(facts.size());
    }

    /** Answers each question with the profile's value, as confirmed. Returns how many were asked. */
    private int answerEveryQuestion(JsonNode facts) {
        int asked = 0;
        for (JsonNode question = nextQuestion(); question != null; question = nextQuestion()) {
            String field = question.get("field").textValue();
            assertThat(facts.has(field)).as(field).isTrue();
            setFact(field, facts.get(field), true);
            assertThat(++asked).isLessThanOrEqualTo(facts.size());
        }
        return asked;
    }

    private static JsonNode golden(String number) {
        return verifiedGoldenProfiles().stream()
                .filter(profile -> profile.get("id").textValue().startsWith(number + "-")).findFirst().orElseThrow();
    }

    private static JsonNode requirement(JsonNode determination, String ruleId) {
        for (JsonNode requirement : determination.get("requirements")) {
            if (requirement.get("ruleId").textValue().equals(ruleId)) {
                return requirement;
            }
        }
        throw new AssertionError(ruleId + " is not in the determination");
    }

    private int determinationsSaved() {
        return database.sql("SELECT count(*) FROM determination WHERE session_id = ?")
                .param(UUID.fromString(session.substring("/sessions/".length()))).query(Integer.class).single();
    }

    /** Demo case (a), through the API: every fact is confirmed, then the turnover is corrected. */
    @Test
    void savesEachNewResultWithWhatChanged() {
        assertThat(http.getForEntity(session + "/determination", JsonNode.class).getStatusCode().value()).isEqualTo(404);
        upload(Map.of("separated_from_toilet_and_drain", true)); // only a licence looks at this, so registration ignores it
        answerEveryQuestion(golden("02").get("facts"));

        JsonNode first = http.getForObject(session + "/determination", JsonNode.class);
        assertThat(first.get("pathway").textValue()).isEqualTo("REGISTRATION");
        assertThat(http.getForObject(session, JsonNode.class).get("state").textValue()).isEqualTo("CHECKLIST");
        int saved = determinationsSaved();

        setFact("has_pan", true, true); // the same value again: nothing new
        setFact("annual_turnover", 18_000_000, false);
        assertThat(determinationsSaved()).isEqualTo(saved); // waits for the read-back
        assertThat(nextQuestion().get("kind").textValue()).isEqualTo("confirm");
        setFact("annual_turnover", 18_000_000, true);
        assertThat(determinationsSaved()).isEqualTo(saved + 1);

        JsonNode latest = http.getForObject(session + "/determination", JsonNode.class);
        assertThat(latest.get("pathway").textValue()).isEqualTo("STATE_LICENCE");
        // Only the turnover is named, although the licence rules look at facts that registration did not
        assertThat(latest.get("diffFromPrevious").textValue()).startsWith("Pathway changed from Registration to State licence "
                + "because annual_turnover changed from Rs. 1,20,00,000 to Rs. 1,80,00,000.\nRequirements that changed:\n");
        JsonNode declaration = requirement(latest, "DOC-LIC-DECLARATION");
        assertThat(declaration.get("status").textValue()).isEqualTo("APPLICABLE");
        assertThat(declaration.at("/citations/0/page").intValue()).isEqualTo(5);
        assertThat(declaration.get("explanation").textValue()).isNotBlank();
        assertThat(latest.get("ruleTrace").size()).isGreaterThan(latest.get("requirements").size() - 1);
        assertThat(http.getForObject(session, JsonNode.class).get("state").textValue()).isEqualTo("CLARIFY"); // a licence needs more facts
    }

    /** Demo case (e): the facts are complete, but one rule is unclear. */
    @Test
    void escalatesWhenAnApplicableRuleIsUnclear() {
        answerEveryQuestion(golden("10").get("facts"));

        JsonNode result = http.getForObject(session + "/determination", JsonNode.class);
        assertThat(result.get("pathway").textValue()).isEqualTo("REGISTRATION");
        JsonNode unclear = requirement(result, "PATH-UNCLEAR-INTERSTATE-SUPPLY");
        assertThat(unclear.get("status").textValue()).isEqualTo("UNRESOLVED");
        assertThat(unclear.get("waitingFor")).isEmpty();
        assertThat(http.getForObject(session, JsonNode.class).get("state").textValue()).isEqualTo("ESCALATE");
    }

    @Test
    void explainsWrongRequests() {
        assertThat(http.getForEntity("/sessions/" + UUID.randomUUID(), JsonNode.class).getStatusCode().value()).isEqualTo(404);
        assertThat(http.getForEntity("/sessions/not-an-id", JsonNode.class).getStatusCode().value()).isEqualTo(400);
        assertThat(http.postForEntity("/sessions", Map.of("language", "french"), JsonNode.class).getStatusCode().value()).isEqualTo(400);
        assertThat(http.postForEntity("/sessions", Map.of(), JsonNode.class).getStatusCode().value()).isEqualTo(400);
        assertThat(http.postForEntity(session + "/organizer-profile", Map.of(), JsonNode.class).getStatusCode().value()).isEqualTo(400);
        assertThat(setFact("has_pan", null, true).getStatusCode().value()).isEqualTo(400);
        assertThat(setFact("shoe_size", 7, true).getStatusCode().value()).isEqualTo(400);
        assertThat(put("has_pan", Map.of("value", true)).getStatusCode().value()).isEqualTo(400);
        assertThat(put("has_pan", Map.of("confirmed", true)).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void everyEndpointIsInTheContract() throws Exception {
        Map<String, Object> contract = new Yaml().load(Files.readString(Path.of("../docs/api/orchestrator.yaml")));
        var documented = ((Map<?, ?>) contract.get("paths")).entrySet().stream()
                .flatMap(path -> ((Map<?, ?>) path.getValue()).keySet().stream().map(method -> endpoint(method, path.getKey())))
                .toList();

        var built = endpoints.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getValue().getBeanType().getPackageName().startsWith("com.niyamsaathi"))
                .map(entry -> endpoint(entry.getKey().getMethodsCondition().getMethods().iterator().next(),
                        entry.getKey().getPatternValues().iterator().next()))
                .toList();

        assertThat(built).hasSize(7).allMatch(documented::contains);
    }

    /** Such as "get /sessions/{}". The contract and the code may name a path parameter differently. */
    private static String endpoint(Object method, Object path) {
        return (method.toString().toLowerCase() + " " + path).replaceAll("\\{\\w+}", "{}");
    }

    /** Null when there is nothing left to ask. */
    private JsonNode nextQuestion() {
        return http.getForObject(session + "/next-question", JsonNode.class);
    }

    private ResponseEntity<JsonNode> upload(Map<String, Object> facts) {
        return http.postForEntity(session + "/organizer-profile", Map.of("facts", facts), JsonNode.class);
    }

    private ResponseEntity<JsonNode> setFact(String field, Object value, boolean confirmed) {
        var body = new HashMap<String, Object>();
        body.put("value", value);
        body.put("confirmed", confirmed);
        return put(field, body);
    }

    private ResponseEntity<JsonNode> put(String field, Map<String, Object> body) {
        return http.exchange(session + "/facts/" + field, HttpMethod.PUT, new HttpEntity<>(body), JsonNode.class);
    }
}
