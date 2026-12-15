package com.niyamsaathi.orchestrator.rules;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * One profile field from fields.yaml.
 *
 * @param critical the value counts only after the user has confirmed it
 * @param values   allowed values for an enum or a list, each with its name in en, hi and hinglish
 * @param question the question in en, hi and hinglish
 */
public record Field(String name, String type, boolean critical, Map<String, Map<String, String>> values,
                    Map<String, String> question) {

    /** Turns JSON into a Boolean, a Long, a String or a list of Strings, or explains why it does not fit. */
    public Object read(JsonNode json) {
        return switch (type) {
            case "boolean" -> {
                require(json.isBoolean(), "must be true or false");
                yield json.booleanValue();
            }
            case "number" -> {
                require(json.isIntegralNumber() && json.canConvertToLong() && json.longValue() >= 0,
                        "must be a whole number of rupees, zero or more");
                yield json.longValue();
            }
            case "enum" -> {
                require(json.isTextual() && values.containsKey(json.textValue()), "must be one of " + values.keySet());
                yield json.textValue();
            }
            case "list" -> readList(json);
            default -> throw new IllegalStateException("Unknown field type " + type);
        };
    }

    private List<String> readList(JsonNode json) {
        require(json.isArray() && !json.isEmpty(), "must be a list with at least one value");
        for (JsonNode item : json) {
            require(item.isTextual() && values.containsKey(item.textValue()), "can only contain " + values.keySet());
        }
        // Always in the order of fields.yaml, so that the same answer compares as equal
        var given = values.keySet().stream()
                .filter(value -> json.valueStream().anyMatch(item -> item.textValue().equals(value))).toList();
        require(given.size() == 1 || !given.contains("none"), "cannot combine none with another value");
        return given;
    }

    private void require(boolean fits, String problem) {
        if (!fits) {
            throw new InvalidFactException(name + " " + problem);
        }
    }
}
