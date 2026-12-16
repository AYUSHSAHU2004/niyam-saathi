package com.niyamsaathi.orchestrator.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.niyamsaathi.orchestrator.DatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

/** POST /sessions/{id}/messages, with the AI service replaced by a stub. */
@DatabaseTest
class MessagesTest {

    @Autowired
    TestRestTemplate http;

    @MockitoBean
    ExtractionClient extraction;

    String session;

    @BeforeEach
    void startSession() {
        session = "/sessions/" + http.postForObject("/sessions", Map.of("language", "hinglish"), JsonNode.class).get("id").textValue();
    }

    private static ExtractionClient.Fact fact(String field, JsonNode value, String quote) {
        return new ExtractionClient.Fact(field, value, new BigDecimal("0.9"), quote);
    }

    private JsonNode send(String text) {
        return http.postForObject(session + "/messages", Map.of("text", text), JsonNode.class);
    }

    @Test
    void factsFromAMessageAreRecordedAsSaidAndReadBack() {
        String said = "Main namkeen banata hoon, turnover 8 lakh hai";
        var json = JsonNodeFactory.instance;
        when(extraction.extract(eq(said), anyList())).thenReturn(List.of(
                fact("activities", json.arrayNode().add("general_manufacturing"), "namkeen banata hoon"),
                fact("annual_turnover", json.numberNode(800_000), "8 lakh"),
                fact("has_pan", json.nullNode(), null)));

        JsonNode reply = send(said);

        JsonNode activities = reply.at("/session/profile/activities");
        assertThat(activities.get("status").textValue()).isEqualTo("provided");
        assertThat(activities.get("source").textValue()).isEqualTo("speech");
        assertThat(activities.get("evidenceQuote").textValue()).isEqualTo("namkeen banata hoon");
        assertThat(activities.get("confidence").decimalValue()).isEqualByComparingTo("0.9");
        assertThat(reply.at("/session/profile/has_pan/status").textValue()).isEqualTo("missing");
        // a critical fact counts only after it is read back
        assertThat(reply.get("text").textValue()).endsWith("Kya yeh sahi hai?");
    }

    @Test
    void guaranteeRequestIsDeclinedAndEscalated() {
        when(extraction.extract(anyString(), anyList())).thenReturn(List.of());

        JsonNode reply = send("Pakka approve ho jayega na?");

        assertThat(reply.get("text").textValue()).startsWith("Main approval ka vaada nahi kar sakta.");
        assertThat(http.getForObject(session + "/escalations", JsonNode.class).get(0).get("reason").textValue())
                .isEqualTo("GUARANTEE_REQUESTED");
    }

    @Test
    void aiServiceDownIsAClearErrorAndNothingChanges() {
        when(extraction.extract(anyString(), anyList())).thenThrow(new ResourceAccessException("down"));

        var response = http.postForEntity(session + "/messages", Map.of("text", "turnover 8 lakh"), JsonNode.class);

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(http.getForObject(session, JsonNode.class).at("/profile/annual_turnover/status").textValue()).isEqualTo("missing");
        assertThat(http.postForEntity(session + "/messages", Map.of("text", " "), JsonNode.class).getStatusCode().value()).isEqualTo(400);
    }

    private static String anyString() {
        return org.mockito.ArgumentMatchers.anyString();
    }
}
