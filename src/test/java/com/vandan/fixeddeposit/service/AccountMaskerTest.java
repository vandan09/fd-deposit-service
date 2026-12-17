package com.vandan.fixeddeposit.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AccountMaskerTest {

    @Test
    void keepsOnlyTheLastFourDigits() {
        assertThat(AccountMasker.mask("501234567890")).isEqualTo("XXXXXXXX7890");
        assertThat(AccountMasker.mask("123456789")).isEqualTo("XXXXX6789");
    }

    @Test
    void handlesNull() {
        assertThat(AccountMasker.mask(null)).isNull();
    }
}
