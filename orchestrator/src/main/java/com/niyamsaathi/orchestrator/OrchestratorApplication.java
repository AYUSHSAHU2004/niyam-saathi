package com.niyamsaathi.orchestrator;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class OrchestratorApplication {

    public static void main(String[] args) {
        // The PostgreSQL driver sends the machine's time zone, and Windows in India reports "Asia/Calcutta",
        // an old name that the PostgreSQL image refuses.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(OrchestratorApplication.class, args);
    }
}
