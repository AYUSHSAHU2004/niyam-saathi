package com.niyamsaathi.orchestrator.rules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A condition from rules.yaml. The meaning is described at the top of that file. */
public sealed interface Condition {

    Truth evaluate(Map<String, Object> facts);

    /** The unknown facts that keep this condition UNKNOWN. Empty when it is already TRUE or FALSE. */
    Set<String> openFields(Map<String, Object> facts);

    /** Every field that the condition looks at. */
    default Set<String> fields() {
        return switch (this) {
            case All all -> fieldsOf(all.parts());
            case Any any -> fieldsOf(any.parts());
            case Not not -> not.part().fields();
            case Comparison comparison -> Set.of(comparison.field());
        };
    }

    private static Set<String> fieldsOf(List<Condition> parts) {
        var fields = new LinkedHashSet<String>();
        parts.forEach(part -> fields.addAll(part.fields()));
        return fields;
    }

    record All(List<Condition> parts) implements Condition {
        @Override
        public Truth evaluate(Map<String, Object> facts) {
            var results = parts.stream().map(part -> part.evaluate(facts)).toList();
            return results.contains(Truth.FALSE) ? Truth.FALSE
                    : results.contains(Truth.UNKNOWN) ? Truth.UNKNOWN : Truth.TRUE;
        }

        @Override
        public Set<String> openFields(Map<String, Object> facts) {
            return openFieldsOf(this, parts, facts);
        }
    }

    record Any(List<Condition> parts) implements Condition {
        @Override
        public Truth evaluate(Map<String, Object> facts) {
            var results = parts.stream().map(part -> part.evaluate(facts)).toList();
            return results.contains(Truth.TRUE) ? Truth.TRUE
                    : results.contains(Truth.UNKNOWN) ? Truth.UNKNOWN : Truth.FALSE;
        }

        @Override
        public Set<String> openFields(Map<String, Object> facts) {
            return openFieldsOf(this, parts, facts);
        }
    }

    record Not(Condition part) implements Condition {
        @Override
        public Truth evaluate(Map<String, Object> facts) {
            return switch (part.evaluate(facts)) {
                case TRUE -> Truth.FALSE;
                case FALSE -> Truth.TRUE;
                case UNKNOWN -> Truth.UNKNOWN;
            };
        }

        @Override
        public Set<String> openFields(Map<String, Object> facts) {
            return part.openFields(facts);
        }
    }

    /** Compares one fact. The value is a Boolean, a Long, a String or a list of Strings. */
    record Comparison(String field, String op, Object value) implements Condition {
        @Override
        public Truth evaluate(Map<String, Object> facts) {
            Object actual = facts.get(field);
            if (actual == null) {
                return Truth.UNKNOWN;
            }
            return Truth.of(switch (op) {
                case "eq" -> actual.equals(value);
                case "in" -> ((Collection<?>) value).contains(actual);
                case "gt" -> (Long) actual > (Long) value;
                case "lte" -> (Long) actual <= (Long) value;
                case "contains_any" -> ((Collection<?>) actual).stream().anyMatch(((Collection<?>) value)::contains);
                case "contains_only" -> ((Collection<?>) value).containsAll((Collection<?>) actual);
                default -> throw new IllegalArgumentException("Unknown operator " + op);
            });
        }

        @Override
        public Set<String> openFields(Map<String, Object> facts) {
            return facts.get(field) == null ? Set.of(field) : Set.of();
        }
    }

    private static Set<String> openFieldsOf(Condition whole, List<Condition> parts, Map<String, Object> facts) {
        var fields = new LinkedHashSet<String>();
        if (whole.evaluate(facts) == Truth.UNKNOWN) {
            parts.forEach(part -> fields.addAll(part.openFields(facts)));
        }
        return fields;
    }

    /** Reads the YAML form: {all: [...]}, {any: [...]}, {not: ...} or {field, op, value}. */
    static Condition parse(Object yaml) {
        var node = (Map<?, ?>) yaml;
        if (node.containsKey("all")) {
            return new All(parseList(node.get("all")));
        }
        if (node.containsKey("any")) {
            return new Any(parseList(node.get("any")));
        }
        if (node.containsKey("not")) {
            return new Not(parse(node.get("not")));
        }
        Object value = node.get("value");
        return new Comparison((String) node.get("field"), (String) node.get("op"),
                value instanceof Integer number ? Long.valueOf(number) : value);
    }

    private static List<Condition> parseList(Object yaml) {
        var parts = new ArrayList<Condition>();
        ((List<?>) yaml).forEach(part -> parts.add(parse(part)));
        return List.copyOf(parts);
    }
}
