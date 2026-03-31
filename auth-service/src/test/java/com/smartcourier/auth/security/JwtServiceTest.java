package com.smartcourier.auth.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        ReflectionTestUtils.setField(
                jwtService,
                "secret",
                "1234567890123456789012345678901234567890123456789012345678901234"
        );
    }

    @Test
    void generateTokenShouldContainExpectedClaims() {
        String token = jwtService.generateToken("user@example.com", 10L, Set.of("ROLE_CUSTOMER"));

        assertThat(jwtService.extractUsername(token)).isEqualTo("user@example.com");
        assertThat(jwtService.extractExpiration(token)).isAfter(Instant.now());
    }

    @Test
    void isTokenValidShouldReturnTrueForMatchingUser() {
        String token = jwtService.generateToken("user@example.com", 10L, Set.of("ROLE_CUSTOMER"));
        var user = User.withUsername("user@example.com")
                .password("encoded")
                .authorities("ROLE_CUSTOMER")
                .build();

        assertThat(jwtService.isTokenValid(token, user)).isTrue();
    }

    @Test
    void isTokenValidShouldReturnFalseForDifferentUser() {
        String token = jwtService.generateToken("user@example.com", 10L, Set.of("ROLE_CUSTOMER"));
        var user = User.withUsername("admin@example.com")
                .password("encoded")
                .authorities("ROLE_ADMIN")
                .build();

        assertThat(jwtService.isTokenValid(token, user)).isFalse();
    }
}
