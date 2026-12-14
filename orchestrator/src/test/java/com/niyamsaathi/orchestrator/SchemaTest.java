package com.niyamsaathi.orchestrator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Checks that Flyway builds the schema, and that it refuses rows that break a hard rule. */
@DatabaseTest
@Transactional
class SchemaTest {

    @Autowired
    JdbcClient database;

    @Test
    void createsEveryTableAndTheVectorExtension() {
        var tables = database.sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public'").query(String.class).list();

        assertThat(tables).contains("session", "profile_field", "fact_history", "document", "determination",
                "requirement", "issue", "escalation", "decision_pack", "audit_event");
        assertThat(database.sql("SELECT count(*) FROM pg_extension WHERE extname = 'vector'").query(Integer.class).single())
                .isEqualTo(1);
    }

    @Test
    void newSessionStartsAtIntake() {
        assertThat(database.sql("SELECT state FROM session WHERE id = ?").param(newSession()).query(String.class).single())
                .isEqualTo("INTAKE");
    }

    @Test
    void requirementNeedsACitation() {
        long determination = newDetermination();

        assertThatThrownBy(() -> addRequirement(determination, "APPLICABLE", "[]"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void requirementHasOnlyOneStatus() {
        long determination = newDetermination();
        addRequirement(determination, "APPLICABLE", "[{\"page\": 1}]");

        assertThatThrownBy(() -> addRequirement(determination, "UNRESOLVED", "[{\"page\": 1}]"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void verifiedFactNeedsAValueAndASource() {
        UUID session = newSession();

        assertThatThrownBy(() -> database
                .sql("INSERT INTO profile_field (session_id, name, status) VALUES (?, 'a_field', 'verified')")
                .param(session).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID newSession() {
        return database.sql("INSERT INTO session (language) VALUES ('hinglish') RETURNING id").query(UUID.class).single();
    }

    private long newDetermination() {
        return database.sql("INSERT INTO determination (session_id, rule_trace) VALUES (?, '[]') RETURNING id")
                .param(newSession()).query(Long.class).single();
    }

    private void addRequirement(long determination, String status, String citations) {
        database.sql("""
                INSERT INTO requirement (determination_id, rule_id, status, explanation, citations)
                VALUES (?, 'A-RULE', ?, 'text', ?::jsonb)""")
                .params(determination, status, citations).update();
    }
}
