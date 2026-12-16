package com.niyamsaathi.orchestrator.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.niyamsaathi.orchestrator.DatabaseTest;
import com.niyamsaathi.orchestrator.session.ExtractionClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;

/** POST /sessions/{id}/documents, with the AI service's reader replaced by a stub. Made-up documents only. */
@DatabaseTest
class DocumentsTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired
    TestRestTemplate http;

    @MockitoBean
    DocumentClient reader;

    String session;

    @BeforeEach
    void startSession() {
        session = "/sessions/" + http.postForObject("/sessions", Map.of("language", "hinglish"), JsonNode.class).get("id").textValue();
    }

    private void readsAs(String type, DocumentClient.Reading reading) {
        when(reader.read(eq(type), any(), any())).thenReturn(reading);
    }

    private ResponseEntity<JsonNode> upload(String type) {
        var form = new LinkedMultiValueMap<String, Object>();
        var file = new HttpHeaders();
        file.setContentType(MediaType.APPLICATION_PDF);
        form.add("file", new HttpEntity<>(new ByteArrayResource("%PDF-1.4 SAMPLE - NOT A REAL DOCUMENT".getBytes()) {
            @Override
            public String getFilename() {
                return "sample.pdf";
            }
        }, file));
        form.add("type", type);
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return http.postForEntity(session + "/documents", new HttpEntity<>(form, headers), JsonNode.class);
    }

    private static ExtractionClient.Fact turnover(long rupees) {
        return new ExtractionClient.Fact("annual_turnover", JsonNodeFactory.instance.numberNode(rupees), new BigDecimal("0.95"),
                "Total turnover: Rs. " + rupees);
    }

    @Test
    void documentValueThatDiffersFromTheUsersIsAConflict() {
        http.put(session + "/facts/annual_turnover", Map.of("value", 14_000_000, "confirmed", false));
        readsAs("premises_proof", new DocumentClient.Reading(true, TODAY.minusDays(10), null, null, List.of(turnover(17_000_000))));

        var response = upload("premises_proof");

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getBody().get("issues")).isEmpty();
        assertThat(response.getBody().at("/extractedFields/facts/0/value").longValue()).isEqualTo(17_000_000);
        JsonNode field = http.getForObject(session, JsonNode.class).at("/profile/annual_turnover");
        assertThat(field.get("status").textValue()).isEqualTo("conflicting");
        assertThat(field.get("claims").findValuesAsText("source")).containsExactly("speech", "document");
    }

    @Test
    void expiredOldOrUnreadableDocumentsAreFlagged() {
        readsAs("photo_id", new DocumentClient.Reading(true, null, TODAY.minusDays(1), null, List.of()));
        assertThat(upload("photo_id").getBody().get("issues").get(0).textValue()).isEqualTo("expired");

        readsAs("premises_proof", new DocumentClient.Reading(true, TODAY.minusMonths(4), null, null, List.of()));
        assertThat(upload("premises_proof").getBody().get("issues").get(0).textValue()).isEqualTo("older_than_3_months");

        readsAs("pan", new DocumentClient.Reading(false, null, null, null, List.of(turnover(1))));
        JsonNode unreadable = upload("pan").getBody();
        assertThat(unreadable.get("issues").get(0).textValue()).isEqualTo("unreadable");
        assertThat(http.getForObject(session, JsonNode.class).at("/profile/annual_turnover/status").textValue()).isEqualTo("missing");
    }

    @Test
    void photoIdAndPremisesProofAreComparedByAddress() {
        http.put(session + "/facts/premises_address_matches_id", Map.of("value", true, "confirmed", true));
        readsAs("photo_id", new DocumentClient.Reading(true, null, null, "12 Gandhi Road, Kota 324001", List.of()));
        readsAs("premises_proof", new DocumentClient.Reading(true, TODAY, null, "Shop 9, Station Market, Indore 452001", List.of()));

        upload("photo_id");
        upload("premises_proof");

        assertThat(http.getForObject(session, JsonNode.class).at("/profile/premises_address_matches_id/status").textValue())
                .isEqualTo("conflicting");
    }

    @Test
    void unknownDocumentTypeIsRefused() {
        assertThat(upload("passport").getStatusCode().value()).isEqualTo(400);
    }
}
