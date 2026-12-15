package com.niyamsaathi.orchestrator.question;

import java.util.List;
import java.util.stream.Collectors;

import com.niyamsaathi.orchestrator.rules.Field;

/** Reads a critical fact back to the user: the question, the value we have, and "is this right?" */
final class ReadBack {

    private ReadBack() {
    }

    static String text(Field field, Object value, Language language) {
        String question = field.question().get(language.code());
        String answer = inWords(field, value, language);
        return switch (language) {
            case HI -> "%s हमारे पास यह जानकारी है: %s। क्या यह सही है?".formatted(question, answer);
            case HINGLISH -> "%s Hamare paas yeh jaankari hai: %s. Kya yeh sahi hai?".formatted(question, answer);
        };
    }

    private static String inWords(Field field, Object value, Language language) {
        return switch (value) {
            case Boolean answer -> switch (language) {
                case HI -> answer ? "हाँ" : "नहीं";
                case HINGLISH -> answer ? "haan" : "nahi";
            };
            case Long rupees -> (language == Language.HI ? "₹" : "Rs. ") + withIndianCommas(rupees);
            case List<?> items -> items.stream().map(item -> field.values().get(item).get(language.code()))
                    .collect(Collectors.joining("; "));
            default -> field.values().get(value).get(language.code());
        };
    }

    /** 18000000 becomes 1,80,00,000. */
    static String withIndianCommas(long number) {
        return Long.toString(number).replaceAll("(?<=\\d)(?=(\\d\\d)*\\d{3}$)", ",");
    }
}
