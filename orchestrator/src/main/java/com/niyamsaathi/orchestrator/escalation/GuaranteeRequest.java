package com.niyamsaathi.orchestrator.escalation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Pattern;

import com.niyamsaathi.orchestrator.determination.Determination;

/**
 * Finds a request for an approval guarantee in what the user said, such as "Pakka approve ho jayega na?". A fixed list of
 * Hindi, Hinglish and English words, so no model decides it. The assistant never gives such a promise (Hard rule 4) and
 * escalates instead (Hard rule 7).
 */
public final class GuaranteeRequest {

    /** "Guarantee" on its own is always a request for one. */
    private static final Pattern GUARANTEE = Pattern.compile("guarant|gaurant|garant|गारंटी|ग्यारंटी|गॅरंटी");
    /** "Sure" words count only together with an outcome word, so "pakka, turnover 8 lakh hai" is not a request. */
    private static final Pattern SURE = Pattern.compile(
            "pakk[ae]|\\bsure\\b|surely|definitely|100\\s?%|\\bconfirm|certain|पक्का|पक्की|ज़रूर|जरूर|निश्चित");
    private static final Pattern OUTCOME = Pattern.compile(
            "approv|reject|mil jaye|mil jayega|mil jaega|milega|mil hi|pass ho|sanction|मिल जाएगा|मिलेगा|मंज़ूर|मंजूर|अप्रूव|पास हो");

    private GuaranteeRequest() {
    }

    public static boolean isAsking(String said) {
        String text = said.toLowerCase();
        return GUARANTEE.matcher(text).find() || SURE.matcher(text).find() && OUTCOME.matcher(text).find();
    }

    /** @param said the user's words, with ID numbers already masked */
    public static Escalation escalation(String said, Determination determination) {
        var facts = new LinkedHashMap<String, Object>();
        facts.put("said", said);
        facts.put("pathway", determination.pathway());
        return new Escalation("GUARANTEE_REQUESTED", null, facts, List.of(), Texts.guarantee());
    }
}
