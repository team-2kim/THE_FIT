package com.theFit.global.security;

import com.theFit.global.config.JwtConfig;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenServiceTest {

    private JwtTokenService jwtTokenService;
    private JwtEncoder jwtEncoder;

    private static final String ISSUER = "the-fit";

    @BeforeEach
    void setUp() {
        JwtConfig jwtConfig = new JwtConfig();

        String secret = Base64.getEncoder()
                .encodeToString(new byte[32]);

        SecretKey secretKey = jwtConfig.jwtSecretKey(secret);

        jwtEncoder = jwtConfig.jwtEncoder(secretKey);

        JwtDecoder jwtDecoder =
                jwtConfig.jwtDecoder(secretKey, ISSUER);

        jwtTokenService = new JwtTokenService(
                jwtEncoder,
                jwtDecoder,
                ISSUER,
                Duration.ofMinutes(30)
        );
    }

    @Test
    @DisplayName("JWT Access Token 발급 성공")
    void issueAccessToken() {
        Jwt token = jwtTokenService.issueAccessToken(34L);

        assertNotNull(token.getTokenValue());
        assertEquals("34", token.getSubject());
        assertEquals(ISSUER, token.getClaimAsString("iss"));
        assertNotNull(token.getId());
        assertNotNull(token.getIssuedAt());
        assertNotNull(token.getExpiresAt());

        assertEquals(
                1800L,
                Duration.between(
                        token.getIssuedAt(),
                        token.getExpiresAt()
                ).toSeconds()
        );
    }

    @Test
    @DisplayName("정상 JWT 검증 성공")
    void decodeValidToken() {
        Jwt issued = jwtTokenService.issueAccessToken(34L);

        Jwt decoded = jwtTokenService.decode(
                issued.getTokenValue()
        );

        assertEquals("34", decoded.getSubject());
        assertEquals(issued.getId(), decoded.getId());
    }

    @Test
    @DisplayName("로그인마다 서로 다른 토큰 식별자 발급")
    void uniqueTokenId() {
        Jwt first = jwtTokenService.issueAccessToken(34L);
        Jwt second = jwtTokenService.issueAccessToken(34L);

        assertNotEquals(first.getId(), second.getId());
        assertNotEquals(
                first.getTokenValue(),
                second.getTokenValue()
        );
    }

    @Test
    @DisplayName("변조된 JWT 거절")
    void rejectTamperedToken() {
        Jwt token = jwtTokenService.issueAccessToken(34L);

        String[] parts = token.getTokenValue().split("\\.");

        char first = parts[2].charAt(0);

        parts[2] = (first == 'A' ? "B" : "A")
                + parts[2].substring(1);

        String tamperedToken = String.join(".", parts);

        assertThrows(
                JwtException.class,
                () -> jwtTokenService.decode(tamperedToken)
        );
    }

    @Test
    @DisplayName("만료된 JWT 거절")
    void rejectExpiredToken() {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject("34")
                .id(UUID.randomUUID().toString())
                .issuedAt(now.minusSeconds(1800))
                .expiresAt(now.minusSeconds(1))
                .build();

        String token = encode(claims);

        assertThrows(
                JwtException.class,
                () -> jwtTokenService.decode(token)
        );
    }

    @Test
    @DisplayName("잘못된 발급자의 JWT 거절")
    void rejectInvalidIssuer() {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("unknown-service")
                .subject("34")
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(1800))
                .build();

        assertThrows(
                JwtException.class,
                () -> jwtTokenService.decode(encode(claims))
        );
    }

    @Test
    @DisplayName("회원 식별자가 없는 JWT 거절")
    void rejectMissingSubject() {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(1800))
                .build();

        assertThrows(
                JwtException.class,
                () -> jwtTokenService.decode(encode(claims))
        );
    }

    @Test
    @DisplayName("토큰 고유 식별자가 없는 JWT 거절")
    void rejectMissingTokenId() {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject("34")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(1800))
                .build();

        assertThrows(
                JwtException.class,
                () -> jwtTokenService.decode(encode(claims))
        );
    }

    @Test
    @DisplayName("만료 시각이 없는 JWT 거절")
    void rejectMissingExpiration() {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject("34")
                .id(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .build();

        assertThrows(
                JwtException.class,
                () -> jwtTokenService.decode(encode(claims))
        );
    }

    @Test
    @DisplayName("토큰 유효기간을 초 단위로 반환")
    void getExpiresIn() {
        assertEquals(1800L, jwtTokenService.getExpiresIn());
    }

    private String encode(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .build();

        return jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }
}