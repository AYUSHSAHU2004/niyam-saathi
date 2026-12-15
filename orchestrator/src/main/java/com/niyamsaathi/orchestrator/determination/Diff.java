package com.niyamsaathi.orchestrator.determination;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.niyamsaathi.orchestrator.determination.Determination.Requirement;
import com.niyamsaathi.orchestrator.rules.RuleBook;

/** Says in plain English what changed between two determinations, and which facts changed with it. */
public final class Diff {

    private static final Map<String, String> PATHWAY_NAMES = Map.of(
            "REGISTRATION", "Registration", "STATE_LICENCE", "State licence", "CENTRAL_LICENCE", "Central licence");

    private Diff() {
    }

    /** True if the result is the same, so nothing new needs to be saved. */
    public static boolean same(Determination before, Determination after) {
        return Objects.equals(before.pathway(), after.pathway()) && summary(before).equals(summary(after));
    }

    /** Null if nothing changed. */
    public static String describe(RuleBook ruleBook, Determination before, Determination after) {
        if (same(before, after)) {
            return null;
        }
        var lines = new ArrayList<String>();
        String because = because(ruleBook, before.facts(), after.facts());
        if (!Objects.equals(before.pathway(), after.pathway())) {
            lines.add("Pathway changed from %s to %s%s.".formatted(name(before.pathway()), name(after.pathway()), because));
        } else {
            lines.add("The pathway is still %s, but some requirements changed%s.".formatted(name(after.pathway()), because));
        }
        var changed = changedRequirements(before, after);
        if (!changed.isEmpty()) {
            lines.add("Requirements that changed:");
            changed.forEach(line -> lines.add("- " + line));
        }
        return String.join("\n", lines);
    }

    private static String because(RuleBook ruleBook, Map<String, Object> before, Map<String, Object> after) {
        var fields = new LinkedHashSet<String>();
        ruleBook.fields().keySet().stream()
                .filter(field -> !Objects.equals(before.get(field), after.get(field)))
                .forEach(fields::add);
        if (fields.isEmpty()) {
            return "";
        }
        return " because " + fields.stream().map(field -> "%s changed from %s to %s".formatted(field,
                words(ruleBook, field, before.get(field)), words(ruleBook, field, after.get(field))))
                .collect(Collectors.joining(", and "));
    }

    private static String words(RuleBook ruleBook, String field, Object value) {
        return value == null ? "not known" : ruleBook.field(field).describe(value, "en");
    }

    private static String name(String pathway) {
        return pathway == null ? "none" : PATHWAY_NAMES.get(pathway);
    }

    /** One line for each rule whose status, or whether it is met, changed. */
    private static List<String> changedRequirements(Determination before, Determination after) {
        var lines = new ArrayList<String>();
        var ids = new LinkedHashSet<String>();
        before.requirements().forEach(requirement -> ids.add(requirement.rule().id()));
        after.requirements().forEach(requirement -> ids.add(requirement.rule().id()));
        for (String id : ids) {
            String was = state(before.requirement(id).orElse(null));
            String now = state(after.requirement(id).orElse(null));
            if (!was.equals(now)) {
                lines.add("%s: %s -> %s".formatted(id, was, now));
            }
        }
        return lines;
    }

    private static String state(Requirement requirement) {
        if (requirement == null) {
            return "not checked";
        }
        return switch (requirement.met() == null ? "" : requirement.met().name()) {
            case "FALSE" -> requirement.status() + ", not met";
            case "UNKNOWN" -> requirement.status() + ", not known if met";
            default -> requirement.status();
        };
    }

    private static List<String> summary(Determination determination) {
        return determination.requirements().stream()
                .map(requirement -> requirement.rule().id() + "=" + state(requirement) + requirement.waitingFor())
                .toList();
    }
}
