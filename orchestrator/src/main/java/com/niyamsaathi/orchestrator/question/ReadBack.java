package com.niyamsaathi.orchestrator.question;

import com.niyamsaathi.orchestrator.rules.Field;

/** Reads a critical fact back to the user: the question, the value we have, and "is this right?" */
final class ReadBack {

    private ReadBack() {
    }

    static String text(Field field, Object value, Language language) {
        String question = field.question().get(language.code());
        String answer = field.describe(value, language.code());
        return switch (language) {
            case HI -> "%s हमारे पास यह जानकारी है: %s। क्या यह सही है?".formatted(question, answer);
            case HINGLISH -> "%s Hamare paas yeh jaankari hai: %s. Kya yeh sahi hai?".formatted(question, answer);
        };
    }
}
