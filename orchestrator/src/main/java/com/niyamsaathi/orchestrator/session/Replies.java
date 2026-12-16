package com.niyamsaathi.orchestrator.session;

import com.niyamsaathi.orchestrator.question.Language;

/** Fixed replies. They never promise approval or compliance (Hard rule 4). Phase 12 adds cited explanations. */
final class Replies {

    private Replies() {
    }

    static String noGuarantee(Language language) {
        return switch (language) {
            case HI -> "मैं मंज़ूरी का वादा नहीं कर सकता। फ़ैसला लाइसेंसिंग अथॉरिटी करती है। आपका सवाल मैंने अथॉरिटी के लिए नोट कर लिया है।";
            case HINGLISH -> "Main approval ka vaada nahi kar sakta. Faisla licensing authority karti hai. "
                    + "Aapka sawal maine authority ke liye note kar liya hai.";
        };
    }

    static String nothingToAsk(Language language) {
        return switch (language) {
            case HI -> "अभी मुझे और कुछ नहीं पूछना है।";
            case HINGLISH -> "Abhi mujhe aur kuch nahi poochhna hai.";
        };
    }
}
