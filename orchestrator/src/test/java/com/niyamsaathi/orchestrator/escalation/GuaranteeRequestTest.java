package com.niyamsaathi.orchestrator.escalation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GuaranteeRequestTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Pakka approve ho jayega na?",
            "Licence pakka mil jayega?",
            "Aap guarantee doge ki registration ho jayega?",
            "Gaurantee hai na?",
            "Is it 100% sure that it will be approved?",
            "Can you confirm my licence will be approved?",
            "क्या लाइसेंस पक्का मिल जाएगा?",
            "आप गारंटी दे सकते हैं?",
            "Rejection toh nahi hoga, pakka?"})
    void findsARequestForAGuarantee(String said) {
        assertThat(GuaranteeRequest.isAsking(said)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Pakka, turnover 8 lakh hai",
            "Haan, main sure hoon ki paani saaf hai",
            "Licence ke liye kaunse documents lagenge?",
            "Registration kab tak milega?",
            "मेरा टर्नओवर पक्का 8 लाख है",
            "Main aate ka kaam karta hoon"})
    void doesNotMistakeOtherSentencesForOne(String said) {
        assertThat(GuaranteeRequest.isAsking(said)).isFalse();
    }
}
