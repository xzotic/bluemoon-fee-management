package com.bluemoon.auth.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-with-at-least-32-characters";

    @Test
    void generatedTokenContainsUsernameAndIsValid() {
        JwtService jwt = new JwtService(SECRET, 60_000);
        String token = jwt.generateToken("admin", "BQT_ADMIN");

        assertEquals("admin", jwt.extractUsername(token));
        assertTrue(jwt.isTokenValid(token, "admin"));
    }

    @Test
    void tokenIsInvalidForAnotherUsername() {
        JwtService jwt = new JwtService(SECRET, 60_000);
        String token = jwt.generateToken("admin", "BQT_ADMIN");

        assertFalse(jwt.isTokenValid(token, "someone-else"));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        JwtService issuer = new JwtService(SECRET, 60_000);
        JwtService other = new JwtService("a-completely-different-secret-with-32-chars!!", 60_000);
        String token = issuer.generateToken("admin", "BQT_ADMIN");

        assertThrows(Exception.class, () -> other.extractUsername(token));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService jwt = new JwtService(SECRET, -1_000);
        String token = jwt.generateToken("admin", "BQT_ADMIN");

        assertThrows(Exception.class, () -> jwt.extractUsername(token));
    }
}
