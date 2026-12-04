package com.frauddetection.auth.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordPolicyValidatorTest {

    private final PasswordPolicyValidator validator = new PasswordPolicyValidator();

    @Test
    void acceptsValidPasswordWithin72Bytes() {
        assertThat(validator.isValid("Secret123", null)).isTrue();
        assertThat(validator.isValid("a1" + "x".repeat(70), null)).isTrue();
    }

    @Test
    void rejectsTooShortMissingLetterMissingDigitOrOver72Bytes() {
        assertThat(validator.isValid(null, null)).isFalse();
        assertThat(validator.isValid("abc1234", null)).isFalse();
        assertThat(validator.isValid("abcdefgh", null)).isFalse();
        assertThat(validator.isValid("12345678", null)).isFalse();
        assertThat(validator.isValid("a1" + "x".repeat(71), null)).isFalse();
        assertThat(validator.isValid("a1" + "é".repeat(36), null)).isFalse();
    }
}
