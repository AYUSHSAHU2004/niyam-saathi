package com.niyamsaathi.orchestrator.session;

import java.sql.Array;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.niyamsaathi.orchestrator.issues.Issue;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.rules.RuleBook;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Open and settled issues. An issue keeps its row, and so its count of asks, while it stays open. An unclear statement is
 * stored here too, because it is an open issue until the user settles it.
 */
@Repository
class IssueRepository {

    /** As in docs/api/orchestrator.yaml. */
    record Stored(String type, String check, List<String> fields, String questionToAsk, int timesAsked) {
    }

    /** Checks whose issue stays open until an answer settles it. Asking twice without success escalates (Hard rule 7). */
    private static final String[] SETTLED_BY_ANSWERS = {"conflict", "unclear", "low_confidence"};

    private final JdbcClient database;
    private final ObjectMapper json;
    private final RuleBook ruleBook;

    IssueRepository(JdbcClient database, ObjectMapper json, RuleBook ruleBook) {
        this.database = database;
        this.json = json;
        this.ruleBook = ruleBook;
    }

    List<Stored> open(UUID session) {
        return database.sql("""
                SELECT type, "check", fields, question_to_ask, times_asked FROM issue
                WHERE session_id = ? AND resolved_at IS NULL ORDER BY id""").param(session)
                .query((row, number) -> new Stored(row.getString("type"), row.getString("check"), texts(row.getArray("fields")),
                        row.getString("question_to_ask"), row.getInt("times_asked")))
                .list();
    }

    Map<String, Profile.Unclear> unclear(UUID session) {
        var unclear = new HashMap<String, Profile.Unclear>();
        database.sql("""
                SELECT fields[1] AS field, details FROM issue
                WHERE session_id = ? AND "check" = 'unclear' AND resolved_at IS NULL""").param(session)
                .query(row -> {
                    String field = row.getString("field");
                    JsonNode details = parse(row.getString("details"));
                    var options = new ArrayList<Object>();
                    details.get("options").forEach(option -> options.add(readOption(field, option)));
                    unclear.put(field, new Profile.Unclear(details.get("said").textValue(), options,
                            FactSource.of(details.get("source").textValue())));
                });
        return unclear;
    }

    /** One value the field can take. For a list field, that is one item of the list. */
    Object readOption(String field, JsonNode option) {
        if (ruleBook.field(field).type().equals("list")) {
            return ((List<?>) ruleBook.read(field, json.createArrayNode().add(option))).getFirst();
        }
        return ruleBook.read(field, option);
    }

    /**
     * Replaces any open unclear statement about this field. Its question is filled in by the next sync. Another unclear
     * answer to an unclear statement counts as one more ask.
     */
    void addUnclear(UUID session, String field, Profile.Unclear statement) {
        int asked = database.sql("""
                SELECT coalesce(max(times_asked) + 1, 0) FROM issue
                WHERE session_id = ? AND "check" = 'unclear' AND fields = ?::text[] AND resolved_at IS NULL""")
                .params(session, new String[] {field}).query(Integer.class).single();
        settleUnclear(session, field);
        database.sql("""
                INSERT INTO issue (session_id, type, "check", fields, details, times_asked)
                VALUES (?, 'ambiguous', 'unclear', ?::text[], ?::jsonb, ?)""")
                .params(session, new String[] {field}, write(statement), asked).update();
    }

    /** For each field, how many answers have left its conflict, unclear or low-confidence issue open. */
    Map<String, Integer> asked(UUID session) {
        var asked = new HashMap<String, Integer>();
        database.sql("""
                SELECT fields[1] AS field, max(times_asked) AS asked FROM issue
                WHERE session_id = ? AND resolved_at IS NULL AND "check" = ANY (?::text[]) GROUP BY fields[1]""")
                .params(session, SETTLED_BY_ANSWERS)
                .query(row -> {
                    asked.put(row.getString("field"), row.getInt("asked"));
                });
        return asked;
    }

    /** Fields with an open issue that an answer about them may settle. */
    Set<String> settledByAnswers(UUID session) {
        var fields = new HashSet<String>();
        open(session).stream().filter(issue -> Set.of(SETTLED_BY_ANSWERS).contains(issue.check()))
                .forEach(issue -> fields.addAll(issue.fields()));
        return fields;
    }

    void settleUnclear(UUID session, String field) {
        database.sql("""
                UPDATE issue SET resolved_at = now()
                WHERE session_id = ? AND "check" = 'unclear' AND fields = ?::text[] AND resolved_at IS NULL""")
                .params(session, new String[] {field}).update();
    }

    /**
     * Opens issues that are new, updates the words of the others, and settles those that are gone.
     *
     * @param answered fields the user just answered about. An issue about one of them that is still open was asked once more.
     */
    void sync(UUID session, List<Issue> current, Set<String> answered) {
        var stillOpen = new ArrayList<String>();
        for (Issue issue : current) {
            String[] fields = issue.fields().toArray(String[]::new);
            boolean askedAgain = Set.of(SETTLED_BY_ANSWERS).contains(issue.check()) && answered.containsAll(issue.fields());
            int updated = database.sql("""
                    UPDATE issue SET question_to_ask = ?, times_asked = times_asked + ?
                    WHERE session_id = ? AND "check" = ? AND fields = ?::text[] AND resolved_at IS NULL""")
                    .params(issue.questionToAsk(), askedAgain ? 1 : 0, session, issue.check(), fields).update();
            if (updated == 0) {
                database.sql("""
                        INSERT INTO issue (session_id, type, "check", fields, question_to_ask)
                        VALUES (?, ?, ?, ?::text[], ?)""")
                        .params(session, issue.type(), issue.check(), fields, issue.questionToAsk()).update();
            }
            stillOpen.add(issue.check() + ":" + String.join(",", issue.fields()));
        }
        database.sql("""
                UPDATE issue SET resolved_at = now()
                WHERE session_id = ? AND resolved_at IS NULL AND NOT ("check" || ':' || array_to_string(fields, ',') = ANY (?::text[]))""")
                .params(session, stillOpen.toArray(String[]::new)).update();
    }

    private static List<String> texts(Array array) throws SQLException {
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
