package com.interviewplatform.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StrongPasswordValidatorTest {

    @Test
    void acceptsAStrongPassword() {
        assertThat(StrongPasswordValidator.isStrong("Str0ng!Passw0rd")).isTrue();
    }

    @Test
    void rejectsWeakPasswords() {
        assertThat(StrongPasswordValidator.isStrong(null)).isFalse();
        assertThat(StrongPasswordValidator.isStrong("Sh0rt!")).isFalse();
        assertThat(StrongPasswordValidator.isStrong("alllowercase1!")).isFalse();
        assertThat(StrongPasswordValidator.isStrong("ALLUPPERCASE1!")).isFalse();
        assertThat(StrongPasswordValidator.isStrong("NoDigitsHere!!")).isFalse();
        assertThat(StrongPasswordValidator.isStrong("NoSpecial12345")).isFalse();
    }

    @Test
    void rejectsPasswordsLongerThanBcryptAllows() {
        assertThat(StrongPasswordValidator.isStrong("Aa1!" + "x".repeat(70))).isFalse();
    }
}
