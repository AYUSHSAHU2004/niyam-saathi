package com.niyamsaathi.orchestrator.health;

import java.net.http.HttpClient;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

@RestController
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final JdbcClient database;
    private final RestClient aiService;

    public HealthController(JdbcClient database, @Value("${ai-service.url}") String aiServiceUrl) {
        this.database = database;
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        requests.setReadTimeout(TIMEOUT);
        this.aiService = RestClient.builder().baseUrl(aiServiceUrl).requestFactory(requests).build();
    }

    @GetMapping("/health")
    public ResponseEntity<Health> health() {
        Health health = Health.of(
                works("Database", () -> database.sql("SELECT 1").query(Integer.class).single()),
                works("AI service", () -> aiService.get().uri("/health").retrieve().toBodilessEntity()));
        return ResponseEntity.status(health.isOk() ? 200 : 503).body(health);
    }

    private static boolean works(String name, Runnable check) {
        try {
            check.run();
            return true;
        } catch (RuntimeException e) {
            log.warn("{} is down: {}", name, e.getMessage());
            return false;
        }
    }
}
