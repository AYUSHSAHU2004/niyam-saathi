package com.niyamsaathi.orchestrator.session;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.FieldStatus;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.profile.ProfileField;
import com.niyamsaathi.orchestrator.question.Language;
import com.niyamsaathi.orchestrator.rules.RuleBook;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class SessionRepository {

    private final JdbcClient database;
    private final ObjectMapper json;
    private final RuleBook ruleBook;
    private final IssueRepository issues;

    SessionRepository(JdbcClient database, ObjectMapper json, RuleBook ruleBook, IssueRepository issues) {
        this.database = database;
        this.json = json;
        this.ruleBook = ruleBook;
        this.issues = issues;
    }

    UUID create(Language language) {
        return database.sql("INSERT INTO session (language) VALUES (?) RETURNING id")
                .param(language.code()).query(UUID.class).single();
    }

    Session get(UUID id) {
        return read(id, "");
    }

    /** Also makes other changes to this session wait until the transaction ends. */
    Session getForUpdate(UUID id) {
        return read(id, " FOR UPDATE");
    }

    private Session read(UUID id, String lock) {
        return database.sql("SELECT state, language, created_at FROM session WHERE id = ?" + lock).param(id)
                .query((row, number) -> new Session(id, Session.State.valueOf(row.getString("state")),
                        Language.valueOf(row.getString("language").toUpperCase()),
                        row.getObject("created_at", OffsetDateTime.class).toInstant(), readProfile(id)))
                .optional().orElseThrow(SessionNotFoundException::new);
    }

    private Profile readProfile(UUID id) {
        Map<String, ProfileField> known = new HashMap<>();
        database.sql("SELECT * FROM profile_field WHERE session_id = ?").param(id)
                .query((ResultSet row) -> {
                    String name = row.getString("name");
                    known.put(name, readField(name, row));
                });
        return Profile.of(ruleBook, known, issues.unclear(id));
    }

    private ProfileField readField(String name, ResultSet row) throws SQLException {
        String value = row.getString("value");
        List<Claim> claims = new ArrayList<>();
        for (JsonNode claim : parse(row.getString("claims"))) {
            claims.add(new Claim(ruleBook.read(name, claim.get("value")), FactSource.of(claim.get("source").textValue()),
                    claim.hasNonNull("confidence") ? claim.get("confidence").decimalValue() : null,
                    claim.path("evidenceQuote").textValue()));
        }
        return new ProfileField(value == null ? null : ruleBook.read(name, parse(value)), FactSource.of(row.getString("source")),
                row.getObject("confidence", BigDecimal.class), FieldStatus.of(row.getString("status")),
                row.getString("evidence_quote"), claims);
    }

    void saveField(UUID id, String name, ProfileField field) {
        database.sql("""
                INSERT INTO profile_field (session_id, name, value, source, confidence, status, evidence_quote, claims)
                VALUES (:id, :name, :value::jsonb, :source, :confidence, :status, :quote, :claims::jsonb)
                ON CONFLICT (session_id, name) DO UPDATE SET value = excluded.value, source = excluded.source,
                    confidence = excluded.confidence, status = excluded.status, evidence_quote = excluded.evidence_quote,
                    claims = excluded.claims""")
                .param("id", id).param("name", name).param("value", write(field.value()))
                .param("source", field.source() == null ? null : field.source().code())
                .param("confidence", field.confidence()).param("status", field.status().code())
                .param("quote", field.evidenceQuote()).param("claims", write(field.claims())).update();
    }

    void addHistory(UUID id, String name, Object oldValue, Object newValue, String reason) {
        database.sql("""
                INSERT INTO fact_history (session_id, field_name, old_value, new_value, reason)
                VALUES (?, ?, ?::jsonb, ?::jsonb, ?)""")
                .params(id, name, write(oldValue), write(newValue), reason).update();
    }

    void changeState(UUID id, Session.State from, Session.State to) {
        database.sql("UPDATE session SET state = ? WHERE id = ?").params(to.name(), id).update();
        database.sql("INSERT INTO audit_event (session_id, type, details) VALUES (?, 'STATE_CHANGED', ?::jsonb)")
                .params(id, write(Map.of("from", from, "to", to))).update();
    }

    private String write(Object value) {
        try {
            return value == null ? null : json.writeValueAsString(value);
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
