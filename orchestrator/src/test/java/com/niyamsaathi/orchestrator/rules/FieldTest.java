package com.niyamsaathi.orchestrator.rules;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static com.niyamsaathi.orchestrator.TestData.json;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FieldTest {

    @Test
    void readsEachTypeOfField() {
        assertThat(RULES.read("has_pan", json("true"))).isEqualTo(true);
        assertThat(RULES.read("annual_turnover", json("15000000"))).isEqualTo(15_000_000L);
        assertThat(RULES.read("legal_form", json("\"company\""))).isEqualTo("company");
    }

    @Test
    void listsAlwaysHaveTheSameOrder() {
        assertThat(RULES.read("activities", json("[\"catering\", \"retail\", \"catering\"]")))
                .isEqualTo(List.of("retail", "catering"))
                .isEqualTo(RULES.read("activities", json("[\"retail\", \"catering\"]")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "has_pan|null", "has_pan|\"yes\"", "has_pan|1",
            "annual_turnover|-1", "annual_turnover|1.5", "annual_turnover|\"1 crore\"", "annual_turnover|99999999999999999999",
            "legal_form|\"club\"", "legal_form|[\"company\"]",
            "activities|[]", "activities|\"retail\"", "activities|[\"astrology\"]", "activities|[1]",
            "special_products|[\"none\", \"health_supplement\"]"})
    void refusesAValueThatDoesNotFit(String field, String value) {
        assertThatThrownBy(() -> RULES.read(field, json(value)))
                .isInstanceOf(InvalidFactException.class).hasMessageStartingWith(field);
    }

    @Test
    void pathwayIsNotAFieldThatAnyoneCanSet() {
        assertThatThrownBy(() -> RULES.read("pathway", json("\"REGISTRATION\""))).isInstanceOf(InvalidFactException.class);
    }
}
