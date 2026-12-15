package com.niyamsaathi.orchestrator.session;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.niyamsaathi.orchestrator.determination.Determination;
import com.niyamsaathi.orchestrator.rules.Truth;
import com.niyamsaathi.orchestrator.rules.RuleBook;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Saved results of the rules engine. A session's newest one is its current result. */
@Repository
class DeterminationRepository {

    /** As in docs/api/orchestrator.yaml. */
    record Saved(String pathway, List<RequirementView> requirements, JsonNode ruleTrace, String diffFromPrevious,
                 String createdAt) {
    }

    record RequirementView(String ruleId, String status, String explanation, JsonNode citations, String met,
                           List<String> waitingFor) {
    }

    private final JdbcClient database;
    private final ObjectMapper json;
    private final RuleBook ruleBook;

    DeterminationRepository(JdbcClient database, ObjectMapper json, RuleBook ruleBook) {
        this.database = database;
        this.json = json;
        this.ruleBook = ruleBook;
    }

    /** The newest saved result, rebuilt so that it can be compared with a new one. */
    Optional<Determination> latestResult(UUID session) {
        var savedFacts = database.sql("SELECT facts FROM determination WHERE session_id = ? ORDER BY id DESC LIMIT 1")
                .param(session).query(String.class).optional();
        return latest(session).map(saved -> {
            var facts = new HashMap<String, Object>();
            parse(savedFacts.orElseThrow()).properties()
                    .forEach(fact -> facts.put(fact.getKey(), ruleBook.read(fact.getKey(), fact.getValue())));
            var requirements = saved.requirements().stream().map(requirement -> new Determination.Requirement(
                    ruleBook.rule(requirement.ruleId()), requirement.status(),
                    requirement.met() == null ? null : Truth.valueOf(requirement.met()), requirement.waitingFor())).toList();
            return new Determination(saved.pathway(), requirements, List.of(), facts, List.of());
        });
    }

    void save(UUID session, Determination determination, String diff) {
        long id = database.sql("""
                INSERT INTO determination (session_id, pathway, rule_trace, diff_from_previous, facts)
                VALUES (?, ?, ?::jsonb, ?, ?::jsonb) RETURNING id""")
                .params(session, determination.pathway(), write(determination.trace()), diff, write(determination.facts()))
                .query(Long.class).single();
        for (var requirement : determination.requirements()) {
            database.sql("""
                    INSERT INTO requirement (determination_id, rule_id, status, explanation, citations, met, waiting_for)
                    VALUES (?, ?, ?, ?, ?::jsonb, ?, ?)""")
                    .params(id, requirement.rule().id(), requirement.status(), requirement.rule().description(),
                            write(requirement.rule().citations()), requirement.met() == null ? null : requirement.met().name(),
                            requirement.waitingFor().toArray(String[]::new))
                    .update();
        }
    }

    Optional<Saved> latest(UUID session) {
        return database.sql("""
                SELECT id, pathway, rule_trace, diff_from_previous, created_at FROM determination
                WHERE session_id = ? ORDER BY id DESC LIMIT 1""").param(session)
                .query((row, number) -> new Saved(row.getString("pathway"), requirements(row.getLong("id")),
                        parse(row.getString("rule_trace")), row.getString("diff_from_previous"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant().toString()))
                .optional();
    }

    private List<RequirementView> requirements(long determination) {
        var order = ruleBook.rules().stream().map(rule -> rule.id()).toList();
        return database.sql("SELECT * FROM requirement WHERE determination_id = ?").param(determination)
                .query((row, number) -> new RequirementView(row.getString("rule_id"), row.getString("status"),
                        row.getString("explanation"), parse(row.getString("citations")), row.getString("met"),
                        texts(row, "waiting_for")))
                .list().stream().sorted(Comparator.comparing(requirement -> order.indexOf(requirement.ruleId()))).toList();
    }

    private static List<String> texts(ResultSet row, String column) throws SQLException {
        Array array = row.getArray(column);
        return List.of((String[]) array.getArray());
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
