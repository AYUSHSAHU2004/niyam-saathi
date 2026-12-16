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
    SessionService service;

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

    private List<JsonNode> escalations() {
        var escalations = new java.util.ArrayList<JsonNode>();
        http.getForObject(session + "/escalations", JsonNode.class).forEach(escalations::add);
        return escalations;
    }

    private JsonNode onlyEscalation(String reason) {
        var found = escalations();
        assertThat(found).hasSize(1);
        assertThat(found.getFirst().get("reason").textValue()).isEqualTo(reason);
        return found.getFirst();
    }

    private String state() {
        return http.getForObject(session, JsonNode.class).get("state").textValue();
    }

    /** Confirms the facts that put the case in this journey, so pathway questions come next. */
    private void confirmJourneyFacts(JsonNode facts) {
        for (String field : List.of("activities", "has_existing_fssai_licence", "premises_location", "special_products",
                "sells_on_own_platform", "premises_in_multiple_states", "supplies_other_states")) {
            if (facts.has(field)) {
                setFact(field, facts.get(field), true);
            }
        }
    }

    private List<JsonNode> openIssues() {
        var issues = new java.util.ArrayList<JsonNode>();
        http.getForObject(session + "/issues", JsonNode.class).forEach(issues::add);
        return issues;
    }

    private JsonNode openIssue(String check) {
        var found = openIssues().stream().filter(issue -> issue.get("check").textValue().equals(check)).toList();
        assertThat(found).as(check).hasSize(1);
        return found.getFirst();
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

    /** Demo case (c), through the API. */
    @Test
    void unclearActivityIsAnIssueUntilTheUserPicksOne() {
        answerEveryQuestion(golden("01").get("facts"));
        var unclear = http.postForEntity(session + "/facts/activities/unclear",
                Map.of("said", "Main aate ka kaam karta hoon", "options", List.of("grain_milling", "retail")), JsonNode.class);
        assertThat(unclear.getStatusCode().value()).isEqualTo(200);

        JsonNode issue = openIssue("unclear");
        assertThat(issue.get("type").textValue()).isEqualTo("ambiguous");
        assertThat(issue.get("questionToAsk").textValue()).startsWith("Aapne kaha: \"Main aate ka kaam karta hoon\".");
        assertThat(nextQuestion().get("questionToAsk")).isNull();
        assertThat(nextQuestion().get("text").textValue()).isEqualTo(issue.get("questionToAsk").textValue());
        assertThat(http.getForObject(session + "/determination", JsonNode.class).get("pathway").isNull()).isTrue();

        setFact("activities", List.of("grain_milling"), true);
        assertThat(openIssues()).noneMatch(open -> open.get("check").textValue().equals("unclear"));
        assertThat(http.getForObject(session + "/determination", JsonNode.class).get("pathway").textValue()).isEqualTo("STATE_LICENCE");
    }

    @Test
    void unclearStatementNeedsOptionsThatFitTheField() {
        var wrong = http.postForEntity(session + "/facts/activities/unclear",
                Map.of("said", "kuch kaam", "options", List.of("astrology")), JsonNode.class);

        assertThat(wrong.getStatusCode().value()).isEqualTo(400);
        assertThat(openIssues()).isEmpty();
    }

    /** Spoken and document values disagree, then the user settles it. */
    @Test
    void conflictIsAnIssueUntilTheUserConfirmsOneValue() {
        answerEveryQuestion(golden("01").get("facts"));
        upload(Map.of("annual_turnover", 17_000_000));

        JsonNode issue = openIssue("conflict");
        assertThat(issue.get("fields").get(0).textValue()).isEqualTo("annual_turnover");
        assertThat(issue.get("questionToAsk").textValue()).contains("Rs. 8,00,000", "Rs. 1,70,00,000");
        assertThat(issue.get("timesAsked").intValue()).isZero();

        setFact("annual_turnover", 17_000_000, true);
        assertThat(openIssues()).noneMatch(open -> open.get("check").textValue().equals("conflict"));
    }

    @Test
    void turnoverNearALimitIsReadBackWithAWarning() {
        upload(Map.of("annual_turnover", 14_500_000));
        for (String field : List.of("activities", "has_existing_fssai_licence", "premises_location")) {
            setFact(field, golden("01").get("facts").get(field), true);
        }

        assertThat(openIssue("near_threshold").get("type").textValue()).isEqualTo("ambiguous");
        assertThat(nextQuestion().get("kind").textValue()).isEqualTo("confirm");
        assertThat(nextQuestion().get("text").textValue()).contains("Rs. 1,50,00,000 ki seema ke kaafi paas hai");

        setFact("annual_turnover", 14_500_000, true);
        assertThat(openIssues()).noneMatch(open -> open.get("check").textValue().equals("near_threshold"));
    }

    /** Phase 13 reads the addresses from documents. Made-up addresses only. */
    @Test
    void addressesOnDocumentsBecomeAFactOrAQuestion() {
        UUID id = UUID.fromString(session.substring("/sessions/".length()));
        answerEveryQuestion(golden("01").get("facts")); // the user said the addresses match

        service.compareAddresses(id, "12 Gandhi Road, Kota 324001", "12 Gandhi Road, Kota 324009");
        assertThat(openIssue("conflict").get("fields").get(0).textValue()).isEqualTo("premises_address_matches_id");

        setFact("premises_address_matches_id", false, true);
        service.compareAddresses(id, "12 Gandhi Road, Kota", "12 Gandhi Road, Near Bus Stand, Kota");
        JsonNode unsure = openIssue("unclear");
        assertThat(unsure.get("questionToAsk").textValue()).startsWith("Documents se yeh saaf nahi hua: photo ID par pata hai");
    }

    @Test
    void notMetConditionIsListedWithoutAQuestion() {
        var facts = (com.fasterxml.jackson.databind.node.ObjectNode) golden("01").get("facts").deepCopy();
        facts.put("has_potable_water", false);
        answerEveryQuestion(facts);

        JsonNode issue = openIssue("not_met");
        assertThat(issue.get("fields").get(0).textValue()).isEqualTo("has_potable_water");
        assertThat(issue.get("questionToAsk").isNull()).isTrue();
    }

    /** Golden case 18 through the API: the conflict stays open after two answers. */
    @Test
    void conflictStillOpenAfterTwoAnswersIsEscalatedAndNotAskedAgain() {
        confirmJourneyFacts(golden("17").get("facts"));
        upload(Map.of("annual_turnover", 17_000_000));
        setFact("annual_turnover", 14_000_000, false); // the conflict starts
        assertThat(openIssue("conflict").get("timesAsked").intValue()).isZero();

        setFact("annual_turnover", 14_000_000, false); // asked once: the same answer again
        assertThat(openIssue("conflict").get("timesAsked").intValue()).isEqualTo(1);
        assertThat(escalations()).isEmpty();

        setFact("annual_turnover", 15_500_000, false); // asked twice: a third value
        JsonNode escalation = onlyEscalation("STILL_OPEN_AFTER_TWO_ASKS");
        assertThat(escalation.get("subject").textValue()).isEqualTo("annual_turnover");
        assertThat(escalation.get("questionForAuthority").textValue()).contains("Rs. 1,70,00,000 (organizer)", "Rs. 1,40,00,000 (speech)");
        assertThat(escalation.get("citations")).isNotEmpty();
        assertThat(http.getForEntity(session + "/next-question", JsonNode.class).getStatusCode().value()).isEqualTo(204);
        assertThat(state()).isEqualTo("ESCALATE");

        setFact("annual_turnover", 17_000_000, true); // settled after all
        assertThat(escalations()).isEmpty();
        assertThat(state()).isNotEqualTo("ESCALATE");
    }

    @Test
    void valueSaidWithLowConfidenceIsReadBackAndDoesNotCount() {
        answerEveryQuestion(golden("01").get("facts"));
        put("has_waste_disposal", Map.of("value", false, "confirmed", false, "confidence", 0.3, "evidenceQuote", "kooda bahar"));

        assertThat(openIssue("low_confidence").get("questionToAsk").textValue()).contains("Humein yeh theek se samajh nahi aaya");
        assertThat(nextQuestion().get("kind").textValue()).isEqualTo("confirm");
        // The unsure "no" never counts: the condition is not marked as not met, and no new result is saved until the read-back
        assertThat(requirement(http.getForObject(session + "/determination", JsonNode.class), "COND-REG-WASTE")
                .get("met").textValue()).isNotEqualTo("FALSE");
        assertThat(openIssues()).noneMatch(issue -> issue.get("check").textValue().equals("not_met"));
        assertThat(put("has_pan", Map.of("value", true, "confirmed", false, "confidence", 1.5)).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void guaranteeRequestIsEscalatedAndStaysOpen() {
        UUID id = UUID.fromString(session.substring("/sessions/".length()));
        answerEveryQuestion(golden("01").get("facts"));

        assertThat(service.checkForGuaranteeRequest(id, "Turnover 8 lakh hai")).isFalse();
        assertThat(service.checkForGuaranteeRequest(id, "Pakka approve ho jayega na? Mera PAN AAAAA0000A hai")).isTrue();

        JsonNode escalation = onlyEscalation("GUARANTEE_REQUESTED");
        assertThat(escalation.at("/facts/said").textValue()).isEqualTo("Pakka approve ho jayega na? Mera PAN [ID removed] hai");
        assertThat(escalation.at("/facts/pathway").textValue()).isEqualTo("REGISTRATION");
        assertThat(state()).isEqualTo("ESCALATE");

        setFact("has_insect_screens", true, true); // later changes do not settle it
        assertThat(escalations()).hasSize(1);
    }

    @Test
    void caseOutsideTheJourneyIsEscalated() {
        setFact("premises_location", "railway_station", true);

        JsonNode escalation = onlyEscalation("OUT_OF_SCOPE");
        assertThat(escalation.get("subject").textValue()).isEqualTo("ESC-SPECIAL-PREMISES");
        assertThat(escalation.at("/facts/premises_location").textValue()).isEqualTo("railway_station");
        assertThat(state()).isEqualTo("ESCALATE");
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

        assertThat(built).hasSize(11).allMatch(documented::contains);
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
