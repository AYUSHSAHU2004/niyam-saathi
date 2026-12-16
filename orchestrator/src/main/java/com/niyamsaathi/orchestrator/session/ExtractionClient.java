package com.niyamsaathi.orchestrator.session;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Calls POST /extract-facts of the AI service (docs/api/ai-service.yaml). It returns facts only, never a pathway. */
@Component
public class ExtractionClient {

    /** @param value null when the fact was not stated */
    public record Fact(String field, JsonNode value, BigDecimal confidence, String evidenceQuote) {
    }

    record Response(List<Fact> facts, Map<String, String> model) {
    }

    private final RestClient aiService;

    ExtractionClient(@Value("${ai-service.url}") String url) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        requests.setReadTimeout(Duration.ofSeconds(60)); // the Claude extractor can take some seconds
        this.aiService = RestClient.builder().baseUrl(url).requestFactory(requests).build();
    }

    public List<Fact> extract(String text, List<String> fields) {
        Response response = aiService.post().uri("/extract-facts").body(Map.of("text", text, "fields", fields))
                .retrieve().body(Response.class);
        return response == null ? List.of() : response.facts();
    }
}
