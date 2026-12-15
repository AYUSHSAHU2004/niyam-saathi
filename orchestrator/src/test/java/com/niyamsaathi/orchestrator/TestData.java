package com.niyamsaathi.orchestrator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.niyamsaathi.orchestrator.rules.RuleBook;

/** The real rules and the golden profiles. The unseen profiles are never read (see fixtures/README.md). */
public final class TestData {

    public static final RuleBook RULES = RuleBook.load(Path.of("../rules"));
    private static final ObjectMapper JSON = new ObjectMapper();

    private TestData() {
    }

    /** Only answers that the project owner has verified may be used in a test. */
    public static List<JsonNode> verifiedGoldenProfiles() {
        try (var files = Files.newDirectoryStream(Path.of("../fixtures/golden"), "*.json")) {
            var profiles = new ArrayList<JsonNode>();
            for (Path file : files) {
                JsonNode profile = JSON.readTree(file.toFile());
                if (profile.get("labelStatus").textValue().equals("VERIFIED")) {
                    profiles.add(profile);
                }
            }
            return profiles;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Map<String, Object> facts(JsonNode golden) {
        var facts = new HashMap<String, Object>();
        golden.get("facts").properties().forEach(fact -> facts.put(fact.getKey(), RULES.read(fact.getKey(), fact.getValue())));
        return facts;
    }

    public static JsonNode json(String text) {
        try {
            return JSON.readTree(text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
