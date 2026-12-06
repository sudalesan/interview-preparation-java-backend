package com.interviewplatform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.interviewplatform.TestProps;

import io.jsonwebtoken.JwtException;

class JwtServiceTest {

    private final JwtService jwt = new JwtService(TestProps.props());

    @Test
    void createdTokenCanBeParsedBack() {
        String token = jwt.createAccessToken(42L, "a@example.com", List.of("USER"));
        JwtService.ParsedToken parsed = jwt.parse(token);
        assertThat(parsed.userId()).isEqualTo(42L);
        assertThat(parsed.email()).isEqualTo("a@example.com");
        assertThat(parsed.roles()).containsExactly("USER");
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwt.createAccessToken(1L, "a@example.com", List.of("USER"));
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("AAA") ? "BBB" : "AAA");
        assertThatThrownBy(() -> jwt.parse(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void payloadChangeInvalidatesTheSignature() {
        String token = jwt.createAccessToken(1L, "a@example.com", List.of("USER"));
        String[] parts = token.split("\\.");
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"1\",\"roles\":[\"ADMIN\"],\"iss\":\"interview-platform\"}".getBytes());
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];
        assertThatThrownBy(() -> jwt.parse(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService shortLived = new JwtService(TestProps.props(TestProps.SECRET, -5, 3600, 10, 100));
        String token = shortLived.createAccessToken(1L, "a@example.com", List.of("USER"));
        assertThatThrownBy(() -> jwt.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        JwtService other = new JwtService(TestProps.props("a-completely-different-secret-0123456789abcdef", 900, 3600, 10, 100));
        String foreign = other.createAccessToken(1L, "a@example.com", List.of("ADMIN"));
        assertThatThrownBy(() -> jwt.parse(foreign)).isInstanceOf(JwtException.class);
    }

    @Test
    void garbageIsRejected() {
        assertThatThrownBy(() -> jwt.parse("not-a-jwt")).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtService(TestProps.props("too-short", 900, 3600, 10, 100)))
                .isInstanceOf(IllegalStateException.class);
    }
}
