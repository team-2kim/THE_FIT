package com.theFit.global.security;

import lombok.RequiredArgsConstructor;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public class AccessTokenStore {

    private static final String KEY_PREFIX =
            "thefit:auth:access:";

    private final StringRedisTemplate redisTemplate;

    // 활성 토큰 등록
    public void save(
            String tokenId,
            Long memberId,
            Instant expiresAt
    ) {

        Duration ttl = Duration.between(
                Instant.now(),
                expiresAt
        );

        if (ttl.isNegative()
                || ttl.isZero()
                || ttl.toMillis() == 0) {

            throw new IllegalArgumentException(
                    "이미 만료된 토큰입니다."
            );
        }

        redisTemplate.opsForValue().set(
                createKey(tokenId),
                memberId.toString(),
                ttl
        );
    }

    // 활성 토큰 및 회원 ID 확인
    public boolean isActive(
            String tokenId,
            Long memberId
    ) {

        String storedMemberId = redisTemplate
                .opsForValue()
                .get(createKey(tokenId));

        return memberId.toString()
                .equals(storedMemberId);
    }

    // 활성 토큰 삭제
    public void delete(String tokenId) {
        redisTemplate.delete(createKey(tokenId));
    }

    // Redis Key 생성
    private String createKey(String tokenId) {
        return KEY_PREFIX + tokenId;
    }
}