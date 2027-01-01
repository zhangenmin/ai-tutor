package com.aitutor.system.security;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtTokenProviderTest {

    private static final String SECRET = "unit-test-secret-key-with-more-than-32-bytes-2026";

    private JwtTokenProvider newProvider(String secret, long expireMinutes) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(secret);
        properties.setIssuer("ai-tutor-test");
        properties.setExpireMinutes(expireMinutes);
        return new JwtTokenProvider(properties);
    }

    @Test
    void shouldGenerateAndParseToken() {
        JwtTokenProvider provider = newProvider(SECRET, 30);
        LoginUser user = new LoginUser(7L, 3L, "admin", "TENANT_ADMIN");

        String token = provider.generateToken(user);
        Optional<LoginUser> parsed = provider.parseToken(token);

        assertTrue(parsed.isPresent());
        assertEquals(user, parsed.get());
        assertEquals(1800L, provider.getExpireSeconds());
    }

    @Test
    void shouldRejectTamperedToken() {
        JwtTokenProvider provider = newProvider(SECRET, 30);
        String token = provider.generateToken(new LoginUser(1L, 1L, "admin", "TENANT_ADMIN"));

        assertTrue(provider.parseToken(token + "tampered").isEmpty());
        assertTrue(provider.parseToken("not-a-jwt").isEmpty());
        assertTrue(provider.parseToken("").isEmpty());
    }

    @Test
    void shouldRejectTokenSignedWithAnotherSecret() {
        String token = newProvider(SECRET, 30).generateToken(new LoginUser(1L, 1L, "admin", "TENANT_ADMIN"));
        JwtTokenProvider other = newProvider("another-secret-key-with-more-than-32-bytes-2026", 30);

        assertTrue(other.parseToken(token).isEmpty());
    }

    @Test
    void shouldFailFastWhenSecretTooShort() {
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> newProvider("too-short", 30));

        assertTrue(exception.getMessage().contains("JWT_SECRET"));
    }

    @Test
    void shouldFailFastWhenExpireMinutesInvalid() {
        assertThrows(IllegalStateException.class, () -> newProvider(SECRET, 0));
    }
}
