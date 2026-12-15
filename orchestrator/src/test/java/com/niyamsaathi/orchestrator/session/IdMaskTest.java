package com.niyamsaathi.orchestrator.session;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IdMaskTest {

    @Test
    void removesIdNumbersAndKeepsAmounts() {
        assertThat(IdMask.mask("PAN AAAAA0000A hai")).isEqualTo("PAN [ID removed] hai");
        assertThat(IdMask.mask("0000 0000 0000")).isEqualTo("[ID removed]");
        assertThat(IdMask.mask("licence 00000000000000.")).isEqualTo("licence [ID removed].");
        assertThat(IdMask.mask("turnover 18000000, 2 orders")).isEqualTo("turnover 18000000, 2 orders");
    }
}
