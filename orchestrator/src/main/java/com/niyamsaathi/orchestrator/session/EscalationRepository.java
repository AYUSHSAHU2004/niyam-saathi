package com.niyamsaathi.orchestrator.session;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.niyamsaathi.orchestrator.escalation.Escalation;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Escalations stay open while their cause lasts, and are settled when it goes away. A guarantee request is a record of what
 * the user asked, so it stays open.
 */
@Repository
class EscalationRepository {

    /** As in docs/api/orchestrator.yaml. */
    record Stored(String reason, String subject, JsonNode facts, JsonNode citations, String questionForAuthority) {
    }

    private static final String GUARANTEE = "GUARANTEE_REQUESTED";

    private final JdbcClient database;
    private final ObjectMapper json;

    EscalationRepository(JdbcClient database, ObjectMapper json) {
        this.database = database;
        this.json = json;
    }

    List<Stored> open(UUID session) {
        return database.sql("""
                SELECT reason, subject, facts, citations, question_for_authority FROM escalation
                WHERE session_id = ? AND resolved_at IS NULL ORDER BY id""").param(session)
                .query((row, number) -> new Stored(row.getString("reason"), row.getString("subject"),
                        parse(row.getString("facts")), parse(row.getString("citations")), row.getString("question_for_authority")))
                .list();
    }

    void add(UUID session, Escalation escalation) {
        database.sql("""
                INSERT INTO escalation (session_id, reason, subject, facts, citations, question_for_authority)
                VALUES (?, ?, ?, ?::jsonb, ?::jsonb, ?)""")
                .params(session, escalation.reason(), escalation.subject(), write(escalation.facts()),
                        write(escalation.citations()), escalation.questionForAuthority())
                .update();
    }

    /** Opens new escalations, refreshes the facts of open ones, and settles those whose cause has gone. */
    void sync(UUID session, List<Escalation> current) {
        var stillOpen = new ArrayList<String>();
        for (Escalation escalation : current) {
            int updated = database.sql("""
                    UPDATE escalation SET facts = ?::jsonb, citations = ?::jsonb, question_for_authority = ?
                    WHERE session_id = ? AND reason = ? AND subject = ? AND resolved_at IS NULL""")
                    .params(write(escalation.facts()), write(escalation.citations()), escalation.questionForAuthority(),
                            session, escalation.reason(), escalation.subject())
                    .update();
            if (updated == 0) {
                add(session, escalation);
            }
            stillOpen.add(escalation.reason() + ":" + escalation.subject());
        }
        database.sql("""
                UPDATE escalation SET resolved_at = now()
                WHERE session_id = ? AND resolved_at IS NULL AND reason <> ?
                    AND NOT (reason || ':' || subject = ANY (?::text[]))""")
                .params(session, GUARANTEE, stillOpen.toArray(String[]::new)).update();
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode parse(String text) {
        try {
            return json.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
