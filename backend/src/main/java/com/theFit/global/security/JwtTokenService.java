package com.theFit.global.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class JwtTokenService {

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;

    private final String issuer;
    private final Duration accessTokenTtl;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            JwtDecoder jwtDecoder,
            @Value("${app.jwt.issuer}") String issuer,
            @Value("${app.jwt.access-token-ttl}")
            Duration accessTokenTtl
    ) {
        if (accessTokenTtl.isNegative()
                || accessTokenTtl.isZero()) {
            throw new IllegalArgumentException(
                    "JWT 유효기간은 양수여야 합니다."
            );
        }

        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
        this.issuer = issuer;
        this.accessTokenTtl = accessTokenTtl;
    }

    // Access Token 발급
    public Jwt issueAccessToken(Long memberId) {

        if (memberId == null || memberId <= 0) {
            throw new IllegalArgumentException(
                    "유효하지 않은 회원 ID입니다."
            );
        }

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(memberId.toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plus(accessTokenTtl))
                .build();

        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        return jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        );
    }

    // JWT 검증
    public Jwt decode(String token) {

        Jwt jwt = jwtDecoder.decode(token);

        if (jwt.getSubject() == null
                || jwt.getSubject().isBlank()
                || jwt.getId() == null
                || jwt.getId().isBlank()
                || jwt.getIssuedAt() == null
                || jwt.getExpiresAt() == null) {

            throw new JwtException(
                    "JWT 필수 Claim이 누락되었습니다."
            );
        }

        if (!jwt.getExpiresAt().isAfter(Instant.now())) {
            throw new JwtException(
                    "만료된 JWT입니다."
            );
        }

        try {
            if (Long.parseLong(jwt.getSubject()) <= 0) {
                throw new NumberFormatException();
            }

        } catch (NumberFormatException e) {
            throw new JwtException(
                    "유효하지 않은 회원 식별자입니다."
            );
        }

        return jwt;
    }

    // Access Token 유효기간 반환 (초)
    public long getExpiresIn() {
        return accessTokenTtl.toSeconds();
    }
}