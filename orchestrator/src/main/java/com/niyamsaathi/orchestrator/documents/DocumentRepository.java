package com.niyamsaathi.orchestrator.documents;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** What was read from each document. The file itself is never stored. */
@Repository
public class DocumentRepository {

    private final JdbcClient database;
    private final ObjectMapper json;

    DocumentRepository(JdbcClient database, ObjectMapper json) {
        this.database = database;
        this.json = json;
    }

    public void save(UUID session, String type, Map<String, Object> extractedFields, List<String> issues) {
        database.sql("INSERT INTO document (session_id, type, extracted_fields, issues) VALUES (?, ?, ?::jsonb, ?::jsonb)")
                .params(session, type, write(extractedFields), write(issues)).update();
    }

    /** The address on the newest readable document of one of these types. */
    public Optional<String> latestAddress(UUID session, List<String> types) {
        return database.sql("""
                SELECT extracted_fields ->> 'address' FROM document
                WHERE session_id = ? AND type = ANY (?::text[]) AND extracted_fields ->> 'address' IS NOT NULL
                ORDER BY created_at DESC LIMIT 1""")
                .params(session, types.toArray(String[]::new)).query(String.class).optional();
    }

    /** Document types the user has given, readable or not. */
    public List<String> types(UUID session) {
        return database.sql("SELECT DISTINCT type FROM document WHERE session_id = ?").param(session).query(String.class).list();
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
