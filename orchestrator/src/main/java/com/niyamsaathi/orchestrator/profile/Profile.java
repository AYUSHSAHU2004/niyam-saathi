package com.niyamsaathi.orchestrator.profile;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.niyamsaathi.orchestrator.rules.RuleBook;

/**
 * The business profile: every field in fields.yaml, in that order. Nothing about a business is known in advance.
 *
 * @param unclear fields with a statement that could mean more than one value, until the user settles it
 */
public record Profile(Map<String, ProfileField> fields, Map<String, Unclear> unclear) {

    /**
     * Something that could mean more than one value, such as "Main aate ka kaam karta hoon".
     *
     * @param said    the words, from the user or from documents
     * @param options the values it could mean. Can be empty.
     */
    public record Unclear(String said, List<Object> options, FactSource source) {
    }

    /** Fills in the fields that are not known yet. */
    public static Profile of(RuleBook ruleBook, Map<String, ProfileField> known) {
        return of(ruleBook, known, Map.of());
    }

    public static Profile of(RuleBook ruleBook, Map<String, ProfileField> known, Map<String, Unclear> unclear) {
        var all = new LinkedHashMap<String, ProfileField>();
        ruleBook.fields().keySet().forEach(name -> all.put(name, known.getOrDefault(name, ProfileField.MISSING)));
        return new Profile(all, Map.copyOf(unclear));
    }

    public ProfileField field(String name) {
        return fields.get(name);
    }

    public Profile with(String name, ProfileField field) {
        var changed = new LinkedHashMap<>(fields);
        changed.put(name, field);
        return new Profile(changed, unclear);
    }

    public Profile withUnclear(String name, Unclear statement) {
        var changed = new HashMap<>(unclear);
        changed.put(name, statement);
        return new Profile(fields, Map.copyOf(changed));
    }

    /** As {@link #usableFacts(RuleBook, double)}, counting a value however unsure its source was. */
    public Map<String, Object> usableFacts(RuleBook ruleBook) {
        return usableFacts(ruleBook, 0);
    }

    /**
     * The facts that rules may use. A critical fact counts only after the user has confirmed it (Hard rule 6). A field with
     * an unclear statement counts as unknown until it is settled, and so does an unconfirmed value read with low confidence.
     *
     * @param minConfidence an unconfirmed value with a lower confidence does not count (Hard rule 7: don't guess)
     */
    public Map<String, Object> usableFacts(RuleBook ruleBook, double minConfidence) {
        var facts = new HashMap<String, Object>();
        fields.forEach((name, field) -> {
            boolean usable = field.status() == FieldStatus.VERIFIED
                    || field.status() == FieldStatus.PROVIDED && !ruleBook.field(name).critical() && !isUnsure(field, minConfidence);
            if (usable && !unclear.containsKey(name)) {
                facts.put(name, field.value());
            }
        });
        return facts;
    }

    /** True for an unconfirmed value that speech or document extraction was not sure of. */
    public static boolean isUnsure(ProfileField field, double minConfidence) {
        return field.status() == FieldStatus.PROVIDED && field.confidence() != null
                && field.confidence().doubleValue() < minConfidence;
    }
}
