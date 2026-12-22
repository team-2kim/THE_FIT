package com.theFit.domain.payment.model.service;

import com.theFit.domain.payment.exception.PaymentErrorCode;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.Collections;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "app.payment.public-base-url=http://localhost:5173",
        "app.payment.session-cookie-secure=false",
        "app.payment.qr-ttl=300s",
        "app.payment.mobile-session-ttl=900s",
        "app.payment.qr-issue-cooldown=1ms"
})
class PaymentSessionServiceIntegrationTest {
    @Autowired private PaymentSessionService sessions;
    @Autowired private StringRedisTemplate redis;

    @Test
    @DisplayName("QR 토큰은 Redis에 해시 키로 저장되며 주문 만료를 넘지 않고 한 번만 교환")
    void tokenIsHashedTtlBoundAndAtomicallyConsumed() throws Exception {
        Long memberId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        String orderNumber = "TF-" + UUID.randomUUID().toString().replace("-", "");
        Instant expires = Instant.now().plusSeconds(20);
        var qr = sessions.issue(memberId, orderNumber, expires);
        String token = token(qr.paymentUrl());
        String tokenHash = hash(token);
        String orderHash = hash(orderNumber);
        String qrKey = "payment:qr:" + tokenHash;
        String pointerKey = "payment:order:" + orderHash + ":qr";
        String cooldownKey = "payment:qr:cooldown:" + memberId + ":" + orderHash;

        assertEquals(43, token.length());
        assertNotEquals(token, redis.opsForValue().get(qrKey));
        assertEquals(orderNumber, redis.opsForValue().get(qrKey));
        assertTrue(redis.getExpire(qrKey, TimeUnit.SECONDS) <= 20);
        assertTrue(qr.expiresAt().isBefore(expires) || qr.expiresAt().equals(expires));

        CountDownLatch start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        sessionIdsForCleanup.clear();
        try {
            var first = pool.submit(() -> exchange(start, token, orderNumber));
            var second = pool.submit(() -> exchange(start, token, orderNumber));
            start.countDown();
            List<Boolean> results = List.of(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
            assertNull(redis.opsForValue().get(qrKey));
            assertNull(redis.opsForValue().get(pointerKey));
            assertEquals(1, sessionIdsForCleanup.size());
            assertNotNull(redis.opsForValue().get("payment:session:" + hash(sessionIdsForCleanup.getFirst())));
        } finally {
            pool.shutdownNow();
            redis.delete(List.of(qrKey, pointerKey, cooldownKey));
            for (String sessionId : sessionIdsForCleanup) redis.delete("payment:session:" + hash(sessionId));
        }
    }

    @Test
    @DisplayName("QR 재발급 시 이전 미사용 QR 토큰은 원자적으로 폐기")
    void reissueInvalidatesPreviousToken() throws Exception {
        Long memberId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        String orderNumber = "TF-" + UUID.randomUUID().toString().replace("-", "");
        Instant expires = Instant.now().plusSeconds(90);
        var first = sessions.issue(memberId, orderNumber, expires);
        Thread.sleep(1100);
        var second = sessions.issue(memberId, orderNumber, expires);
        String oldToken = token(first.paymentUrl());
        String newToken = token(second.paymentUrl());
        String orderHash = hash(orderNumber);
        String pointerKey = "payment:order:" + orderHash + ":qr";
        String cooldownKey = "payment:qr:cooldown:" + memberId + ":" + orderHash;
        try {
            assertNotEquals(oldToken, newToken);
            assertNull(redis.opsForValue().get("payment:qr:" + hash(oldToken)));
            assertEquals(orderNumber, sessions.findOrderNumberForQrToken(newToken));
            BusinessException oldTokenError = assertThrows(BusinessException.class,
                    () -> sessions.findOrderNumberForQrToken(oldToken));
            assertEquals(PaymentErrorCode.PAYMENT_QR_EXPIRED, oldTokenError.getErrorCode());
        } finally {
            redis.delete(List.of(pointerKey, cooldownKey, "payment:qr:" + hash(newToken)));
        }
    }

    private boolean exchange(CountDownLatch start, String token, String orderNumber) throws Exception {
        start.await();
        try {
            var session = sessions.exchange(token, orderNumber);
            synchronized (this) {
                sessionIdsForCleanup.add(session.sessionId());
            }
            return true;
        } catch (BusinessException exception) {
            return false;
        }
    }

    private final List<String> sessionIdsForCleanup = Collections.synchronizedList(new ArrayList<>());

    private String token(String url) {
        return url.substring(url.indexOf("#token=") + 7);
    }

    private String hash(String input) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(input.getBytes(StandardCharsets.UTF_8)));
    }
}
