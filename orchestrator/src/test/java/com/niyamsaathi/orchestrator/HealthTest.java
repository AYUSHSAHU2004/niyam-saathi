package com.niyamsaathi.orchestrator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetSocketAddress;

import com.niyamsaathi.orchestrator.health.Health;
import com.niyamsaathi.orchestrator.health.HealthController;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.core.simple.JdbcClient;

@DatabaseTest
class HealthTest {

    @Autowired
    TestRestTemplate http;

    @Autowired
    JdbcClient database;

    @Test
    void isHealthyWithoutTheAiService() {
        var response = http.getForEntity("/health", Health.class);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(new Health("ok", "ok", "down"));
    }

    @Test
    void reportsTheAiServiceWhenItAnswers() throws IOException {
        HttpServer aiService = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        aiService.createContext("/health", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        aiService.start();
        try {
            var controller = new HealthController(database, "http://localhost:" + aiService.getAddress().getPort());

            assertThat(controller.health().getBody()).isEqualTo(new Health("ok", "ok", "ok"));
        } finally {
            aiService.stop(0);
        }
    }

    @Test
    void isDownWithoutTheDatabase() {
        JdbcClient broken = mock(JdbcClient.class);
        when(broken.sql("SELECT 1")).thenThrow(new CannotGetJdbcConnectionException("no database"));

        var response = new HealthController(broken, "http://localhost:1").health();

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody()).isEqualTo(new Health("down", "down", "down"));
    }
}
