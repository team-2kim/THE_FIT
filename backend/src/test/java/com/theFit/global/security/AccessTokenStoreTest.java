package com.theFit.global.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AccessTokenStoreTest {

    @Autowired
    private AccessTokenStore accessTokenStore;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private final String tokenId =
            UUID.randomUUID().toString();

    private static final Long MEMBER_ID = 34L;

    private String redisKey() {
        return "thefit:auth:access:" + tokenId;
    }

    @AfterEach
    void tearDown() {
        redisTemplate.delete(redisKey());
    }

    @Test
    @DisplayName("활성 토큰 Redis 등록 성공")
    void saveToken() {

        accessTokenStore.save(
                tokenId,
                MEMBER_ID,
                Instant.now().plusSeconds(1800)
        );

        assertEquals(
                "34",
                redisTemplate.opsForValue().get(redisKey())
        );
    }

    @Test
    @DisplayName("토큰 만료 시간 TTL 설정")
    void saveTokenWithTtl() {

        accessTokenStore.save(
                tokenId,
                MEMBER_ID,
                Instant.now().plusSeconds(1800)
        );

        Long ttl = redisTemplate.getExpire(
                redisKey(),
                TimeUnit.SECONDS
        );

        assertNotNull(ttl);
        assertTrue(ttl > 0);
        assertTrue(ttl <= 1800);
    }

    @Test
    @DisplayName("등록된 활성 토큰 확인 성공")
    void isActiveToken() {

        accessTokenStore.save(
                tokenId,
                MEMBER_ID,
                Instant.now().plusSeconds(1800)
        );

        assertTrue(
                accessTokenStore.isActive(tokenId, MEMBER_ID)
        );
    }

    @Test
    @DisplayName("등록되지 않은 토큰은 인증 불가")
    void rejectUnknownToken() {

        assertFalse(
                accessTokenStore.isActive(tokenId, MEMBER_ID)
        );
    }

    @Test
    @DisplayName("회원 ID가 일치하지 않는 토큰 거절")
    void rejectDifferentMember() {

        accessTokenStore.save(
                tokenId,
                MEMBER_ID,
                Instant.now().plusSeconds(1800)
        );

        assertFalse(
                accessTokenStore.isActive(tokenId, 999L)
        );
    }

    @Test
    @DisplayName("활성 토큰 삭제 후 인증 불가")
    void deleteToken() {

        accessTokenStore.save(
                tokenId,
                MEMBER_ID,
                Instant.now().plusSeconds(1800)
        );

        accessTokenStore.delete(tokenId);

        assertFalse(
                accessTokenStore.isActive(tokenId, MEMBER_ID)
        );
    }

    @Test
    @DisplayName("이미 만료된 토큰은 등록 불가")
    void rejectExpiredToken() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accessTokenStore.save(
                        tokenId,
                        MEMBER_ID,
                        Instant.now().minusSeconds(1)
                )
        );

        assertFalse(
                accessTokenStore.isActive(tokenId, MEMBER_ID)
        );
    }
}