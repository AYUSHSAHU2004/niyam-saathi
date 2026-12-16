package com.niyamsaathi.orchestrator.issues;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.question.Language;
import com.niyamsaathi.orchestrator.question.ReadBack;
import com.niyamsaathi.orchestrator.rules.Field;

/** The questions that settle an issue, in Hindi or Hinglish. One question at a time, in plain words. */
final class Texts {

    private static final Map<FactSource, String> SOURCE_HI = Map.of(FactSource.SPEECH, "आपने बताया",
            FactSource.DOCUMENT, "दस्तावेज़ में है", FactSource.ORGANIZER, "ऑर्गनाइज़र की फ़ाइल में है",
            FactSource.USER_CONFIRMED, "आपने पहले पुष्टि की थी");
    private static final Map<FactSource, String> SOURCE_HINGLISH = Map.of(FactSource.SPEECH, "aapne bataya",
            FactSource.DOCUMENT, "document mein hai", FactSource.ORGANIZER, "organizer ki file mein hai",
            FactSource.USER_CONFIRMED, "aapne pehle confirm kiya tha");

    private Texts() {
    }

    /** "Aapne bataya: Rs. 1,40,00,000; document mein hai: Rs. 1,70,00,000. Inmein se sahi kaunsa hai?" */
    static String conflict(Field field, List<Claim> claims, Language language) {
        var parts = new ArrayList<String>();
        for (Claim claim : claims) {
            var source = (language == Language.HI ? SOURCE_HI : SOURCE_HINGLISH).get(claim.source());
            parts.add(source + ": " + field.describe(claim.value(), language.code()));
        }
        String said = String.join("; ", parts);
        return switch (language) {
            case HI -> "%s हमें अलग-अलग जानकारी मिली है। %s। इनमें से सही कौन सा है?".formatted(field.question().get("hi"), said);
            case HINGLISH -> "%s Humein alag-alag jaankari mili hai. %s. Inmein se sahi kaunsa hai?"
                    .formatted(field.question().get("hinglish"), capitalised(said));
        };
    }

    /** Lists what the words could mean, numbered, or asks the field's question if no options are known. */
    static String unclear(Field field, Profile.Unclear statement, Language language) {
        boolean fromUser = statement.source() != FactSource.DOCUMENT;
        String opening = switch (language) {
            case HI -> fromUser ? "आपने कहा: \"%s\"।".formatted(statement.said()) : "दस्तावेज़ों से यह साफ़ नहीं हुआ: %s।".formatted(statement.said());
            case HINGLISH -> fromUser ? "Aapne kaha: \"%s\".".formatted(statement.said())
                    : "Documents se yeh saaf nahi hua: %s.".formatted(statement.said());
        };
        if (statement.options().isEmpty()) {
            return opening + " " + field.question().get(language.code());
        }
        var options = new ArrayList<String>();
        for (int i = 0; i < statement.options().size(); i++) {
            Object option = statement.options().get(i);
            options.add((i + 1) + ") " + field.describe(option instanceof String text && field.type().equals("list")
                    ? List.of(text) : option, language.code()));
        }
        boolean several = field.type().equals("list");
        return switch (language) {
            case HI -> "%s इसके कई मतलब हो सकते हैं: %s। इनमें से कौन सा सही है?%s".formatted(opening, String.join("; ", options),
                    several ? " एक से ज़्यादा भी हो सकते हैं।" : "");
            case HINGLISH -> "%s Iske kai matlab ho sakte hain: %s. Inmein se kaunsa sahi hai?%s".formatted(opening,
                    String.join("; ", options), several ? " Ek se zyada bhi ho sakte hain." : "");
        };
    }

    /** The usual read-back, with a warning that the number is close to a limit. */
    static String nearThreshold(Field field, Object value, long limit, Language language) {
        String warning = switch (language) {
            case HI -> "यह %s की सीमा के काफ़ी पास है, इसलिए कृपया पूरे साल का कुल, ऑनलाइन और बल्क ऑर्डर मिलाकर, एक बार फिर जाँच लीजिए।"
                    .formatted(field.describe(limit, "hi"));
            case HINGLISH -> "Yeh %s ki seema ke kaafi paas hai, isliye kripya poore saal ka total, online aur bulk orders milakar, "
                    .formatted(field.describe(limit, "hinglish")) + "ek baar phir check kar lijiye.";
        };
        return ReadBack.text(field, value, language, warning);
    }

    /** The usual read-back, saying that we did not understand it clearly. */
    static String unsure(Field field, Object value, Language language) {
        String note = switch (language) {
            case HI -> "हमें यह ठीक से समझ नहीं आया, इसलिए दोबारा पूछ रहे हैं।";
            case HINGLISH -> "Humein yeh theek se samajh nahi aaya, isliye dobara poochh rahe hain.";
        };
        return ReadBack.text(field, value, language, note);
    }

    private static String capitalised(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
