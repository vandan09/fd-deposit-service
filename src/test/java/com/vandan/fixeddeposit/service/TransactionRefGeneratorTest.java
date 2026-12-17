package com.vandan.fixeddeposit.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TransactionRefGeneratorTest {

    private final TransactionRefGenerator generator = new TransactionRefGenerator();

    @Test
    void isTwentyCharactersStartingWithFd() {
        String ref = generator.generate("novio", "key-123");

        assertThat(ref).hasSize(20).startsWith("FD");
        assertThat(ref.substring(2)).matches("[0-9a-f]{18}");
    }

    @Test
    void sameClientAndKeyAlwaysGiveTheSameRef() {
        assertThat(generator.generate("novio", "key-123")).isEqualTo(generator.generate("novio", "key-123"));
    }

    @Test
    void differentClientOrKeyGivesADifferentRef() {
        String ref = generator.generate("novio", "key-123");

        assertThat(generator.generate("other", "key-123")).isNotEqualTo(ref);
        assertThat(generator.generate("novio", "key-124")).isNotEqualTo(ref);
    }
}
