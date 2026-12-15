package com.niyamsaathi.orchestrator.profile;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.niyamsaathi.orchestrator.rules.RuleBook;

/** The business profile: every field in fields.yaml, in that order. Nothing about a business is known in advance. */
public record Profile(Map<String, ProfileField> fields) {

    /** Fills in the fields that are not known yet. */
    public static Profile of(RuleBook ruleBook, Map<String, ProfileField> known) {
        var all = new LinkedHashMap<String, ProfileField>();
        ruleBook.fields().keySet().forEach(name -> all.put(name, known.getOrDefault(name, ProfileField.MISSING)));
        return new Profile(all);
    }

    public ProfileField field(String name) {
        return fields.get(name);
    }

    public Profile with(String name, ProfileField field) {
        var changed = new LinkedHashMap<>(fields);
        changed.put(name, field);
        return new Profile(changed);
    }

    /** The facts that rules may use. A critical fact counts only after the user has confirmed it (Hard rule 6). */
    public Map<String, Object> usableFacts(RuleBook ruleBook) {
        var facts = new HashMap<String, Object>();
        fields.forEach((name, field) -> {
            boolean usable = field.status() == FieldStatus.VERIFIED
                    || field.status() == FieldStatus.PROVIDED && !ruleBook.field(name).critical();
            if (usable) {
                facts.put(name, field.value());
            }
        });
        return facts;
    }
}
