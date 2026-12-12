package com.linkforge.security;

import com.linkforge.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "linkforge-test-secret-key-at-least-32-bytes-long-12345";

    @Test
    void shouldGenerateAndValidateJwtToken() {
        JwtService jwtService = new JwtService(new JwtProperties(TEST_SECRET, 900_000L));
        UserPrincipal principal = new UserPrincipal(42L, "John", "john@example.com", "hash");

        String token = jwtService.generateAccessToken(principal);
        Claims claims = jwtService.parseAndValidate(token);

        assertThat(claims.getSubject()).isEqualTo("42");
        assertThat(claims.get("email", String.class)).isEqualTo("john@example.com");
        assertThat(claims.get("name", String.class)).isEqualTo("John");
    }

    @Test
    void shouldRejectInvalidJwtSignature() {
        JwtService issuer = new JwtService(new JwtProperties(TEST_SECRET, 900_000L));
        JwtService verifier = new JwtService(
                new JwtProperties("different-secret-key-at-least-32-bytes-long-99999", 900_000L)
        );
        String token = issuer.generateAccessToken(new UserPrincipal(1L, "John", "john@example.com", "hash"));

        assertThatThrownBy(() -> verifier.parseAndValidate(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void shouldRejectExpiredJwtToken() throws InterruptedException {
        JwtService jwtService = new JwtService(new JwtProperties(TEST_SECRET, 1L));
        String token = jwtService.generateAccessToken(new UserPrincipal(1L, "John", "john@example.com", "hash"));
        Thread.sleep(25);

        assertThatThrownBy(() -> jwtService.parseAndValidate(token))
                .isInstanceOf(ExpiredJwtException.class);
    }
}
