package com.niyamsaathi.orchestrator.rules;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;

/**
 * Everything in rules.yaml and fields.yaml. Both files are the only place for thresholds and questions.
 *
 * @param pathwayOrder highest first
 * @param fields       by name, in the order of fields.yaml
 * @param documents    document types with their English names
 */
public record RuleBook(List<String> pathwayOrder, List<Rule> rules, Map<String, Field> fields, Map<String, String> documents) {

    public Field field(String name) {
        Field field = fields.get(name);
        if (field == null) {
            throw new InvalidFactException("There is no field with this name in fields.yaml");
        }
        return field;
    }

    public Object read(String fieldName, JsonNode json) {
        return field(fieldName).read(json);
    }

    public Rule rule(String id) {
        return rules.stream().filter(rule -> rule.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No rule " + id + " in rules.yaml"));
    }

    public List<Rule> rules(Rule.Type type) {
        return rules.stream().filter(rule -> rule.type() == type).toList();
    }

    @SuppressWarnings("unchecked")
    public static RuleBook load(Path folder) {
        Map<String, Object> rulesFile = yaml(folder.resolve("rules.yaml"));
        Map<String, Object> fieldsFile = yaml(folder.resolve("fields.yaml"));

        var rules = ((List<Map<String, Object>>) rulesFile.get("rules")).stream().map(RuleBook::rule).toList();
        var fields = new LinkedHashMap<String, Field>();
        for (var field : (List<Map<String, Object>>) fieldsFile.get("fields")) {
            fields.put((String) field.get("name"), new Field((String) field.get("name"), (String) field.get("type"),
                    (Boolean) field.get("critical"), (Map<String, Map<String, String>>) field.getOrDefault("values", Map.of()),
                    (Map<String, String>) field.get("question")));
        }
        var documents = new LinkedHashMap<String, String>();
        ((Map<String, Map<String, String>>) rulesFile.get("documents")).forEach((key, names) -> documents.put(key, names.get("en")));
        return new RuleBook((List<String>) rulesFile.get("pathwayOrder"), rules, fields, documents);
    }

    @SuppressWarnings("unchecked")
    private static Rule rule(Map<String, Object> yaml) {
        var outcome = (Map<String, String>) yaml.get("outcome");
        var citations = ((List<Map<String, Object>>) yaml.get("citations")).stream()
                .map(cite -> new Rule.Citation((String) cite.get("file"), (Integer) cite.get("page"),
                        String.valueOf(cite.get("clause")), (String) cite.get("quote")))
                .toList();
        return new Rule((String) yaml.get("id"), Rule.Type.valueOf(((String) yaml.get("type")).toUpperCase()),
                ((String) yaml.get("description")).strip(), Condition.parse(yaml.get("condition")), outcome.get("status"),
                outcome.get("pathway"), yaml.containsKey("metWhen") ? Condition.parse(yaml.get("metWhen")) : null, citations,
                (String) yaml.get("questionForAuthority"));
    }

    private static Map<String, Object> yaml(Path file) {
        var options = new LoaderOptions();
        options.setMaxAliasesForCollections(1000); // rules.yaml reuses conditions and citations many times
        try (var reader = Files.newBufferedReader(file)) {
            return new Yaml(options).load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file.toAbsolutePath(), e);
        }
    }
}
