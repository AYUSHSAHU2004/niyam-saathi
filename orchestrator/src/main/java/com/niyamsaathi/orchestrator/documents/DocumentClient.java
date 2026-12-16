package com.niyamsaathi.orchestrator.documents;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import com.niyamsaathi.orchestrator.session.ExtractionClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Calls POST /read-document of the AI service (docs/api/ai-service.yaml). The file is passed on and never stored. */
@Component
public class DocumentClient {

    /** What the document says. ID numbers are already masked. */
    public record Reading(boolean readable, LocalDate issuedOn, LocalDate expiresOn, String address,
                          List<ExtractionClient.Fact> facts) {
    }

    private final RestClient aiService;

    DocumentClient(@Value("${ai-service.url}") String url) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        requests.setReadTimeout(Duration.ofSeconds(120)); // OCR of a few pages takes some seconds
        this.aiService = RestClient.builder().baseUrl(url).requestFactory(requests).build();
    }

    public Reading read(String type, byte[] file, String contentType) {
        var parts = new MultipartBodyBuilder();
        parts.part("file", new ByteArrayResource(file) {
            @Override
            public String getFilename() {
                return "document";
            }
        }).contentType(MediaType.parseMediaType(contentType));
        parts.part("documentType", type);
        return aiService.post().uri("/read-document").contentType(MediaType.MULTIPART_FORM_DATA).body(parts.build())
                .retrieve().body(Reading.class);
    }
}
