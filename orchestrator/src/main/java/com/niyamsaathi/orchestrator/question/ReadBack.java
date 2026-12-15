package com.niyamsaathi.orchestrator.question;

import com.niyamsaathi.orchestrator.rules.Field;

/** Reads a critical fact back to the user: the question, the value we have, and "is this right?" */
public final class ReadBack {

    private ReadBack() {
    }

    public static String text(Field field, Object value, Language language) {
        return text(field, value, language, null);
    }

    /** @param note said just before "is this right?", or null */
    public static String text(Field field, Object value, Language language, String note) {
        String question = field.question().get(language.code());
        String answer = field.describe(value, language.code());
        String extra = note == null ? "" : " " + note;
        return switch (language) {
            case HI -> "%s हमारे पास यह जानकारी है: %s।%s क्या यह सही है?".formatted(question, answer, extra);
            case HINGLISH -> "%s Hamare paas yeh jaankari hai: %s.%s Kya yeh sahi hai?".formatted(question, answer, extra);
        };
    }
}
