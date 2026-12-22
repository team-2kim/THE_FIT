package com.theFit.domain.payment.model.service;

import com.theFit.domain.payment.config.TossPaymentProperties;
import com.theFit.domain.payment.exception.PaymentErrorCode;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentSessionService {
    public static final String COOKIE_NAME = "THEFIT_PAYMENT_SESSION";
    private static final String QR_PREFIX = "payment:qr:";
    private static final String ORDER_PREFIX = "payment:order:";
    private static final String SESSION_PREFIX = "payment:session:";
    private static final String COOLDOWN_PREFIX = "payment:qr:cooldown:";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final DefaultRedisScript<Long> ISSUE_QR = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 1 then return 0 end
            local previous = redis.call('GET', KEYS[2])
            if previous then redis.call('DEL', ARGV[1] .. previous) end
            redis.call('SET', KEYS[3], ARGV[2], 'EX', ARGV[3])
            redis.call('SET', KEYS[2], ARGV[4], 'EX', ARGV[3])
            redis.call('SET', KEYS[1], '1', 'EX', ARGV[5])
            return 1
            """, Long.class);

    private static final DefaultRedisScript<Long> EXCHANGE_QR = new DefaultRedisScript<>("""
            local orderNumber = redis.call('GET', KEYS[1])
            local active = redis.call('GET', KEYS[2])
            if not orderNumber or active ~= ARGV[1] then return 0 end
            redis.call('DEL', KEYS[1])
            redis.call('DEL', KEYS[2])
            redis.call('SET', KEYS[3], orderNumber, 'EX', ARGV[2])
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final TossPaymentProperties properties;

    public IssuedQr issue(Long memberId, String orderNumber, Instant paymentExpiresAt) {
        URI base = requirePublicBaseUri();
        long remainingSeconds = Duration.between(Instant.now(), paymentExpiresAt).toSeconds();
        long ttl = Math.min(properties.qrTtl().toSeconds(), remainingSeconds);
        if (ttl <= 0) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_EXPIRED);

        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        String tokenHash = sha256(token);
        String orderHash = sha256(orderNumber);
        String qrKey = QR_PREFIX + tokenHash;
        String pointerKey = ORDER_PREFIX + orderHash + ":qr";
        String cooldownKey = COOLDOWN_PREFIX + memberId + ":" + orderHash;
        try {
            Long result = redisTemplate.execute(
                    ISSUE_QR,
                    List.of(cooldownKey, pointerKey, qrKey),
                    QR_PREFIX,
                    orderNumber,
                    Long.toString(ttl),
                    tokenHash,
                    Long.toString(Math.max(1, properties.qrIssueCooldown().toSeconds()))
            );
            if (!Long.valueOf(1).equals(result)) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_QR_RATE_LIMITED);
            }
        } catch (DataAccessException exception) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_SESSION_UNAVAILABLE);
        }

        String baseText = properties.publicBaseUrl().replaceAll("/+$", "");
        String url = baseText + "/pay/mobile#token=" + token;
        return new IssuedQr(url, Instant.now().plusSeconds(ttl));
    }

    public IssuedMobileSession exchange(String token, String orderNumber) {
        requirePublicBaseUri();
        String tokenHash = sha256(token);
        String orderHash = sha256(orderNumber);
        String sessionId = newSessionToken();
        long ttl = Math.max(1, properties.mobileSessionTtl().toSeconds());
        try {
            Long exchanged = redisTemplate.execute(
                    EXCHANGE_QR,
                    List.of(QR_PREFIX + tokenHash, ORDER_PREFIX + orderHash + ":qr", SESSION_PREFIX + sha256(sessionId)),
                    tokenHash,
                    Long.toString(ttl)
            );
            if (!Long.valueOf(1).equals(exchanged)) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_QR_INVALID);
            }
        } catch (DataAccessException exception) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_SESSION_UNAVAILABLE);
        }
        return new IssuedMobileSession(sessionId, orderNumber, Instant.now().plusSeconds(ttl));
    }

    public String findOrderNumberForQrToken(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_QR_INVALID);
        }
        try {
            String orderNumber = redisTemplate.opsForValue().get(QR_PREFIX + sha256(token));
            if (orderNumber == null) throw new BusinessException(PaymentErrorCode.PAYMENT_QR_EXPIRED);
            return orderNumber;
        } catch (DataAccessException exception) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_SESSION_UNAVAILABLE);
        }
    }

    public String resolveMobileOrderNumber(String sessionId) {
        if (sessionId == null || sessionId.isBlank() || sessionId.length() > 100) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_SESSION_INVALID);
        }
        try {
            String orderNumber = redisTemplate.opsForValue().get(SESSION_PREFIX + sha256(sessionId));
            if (orderNumber == null) throw new BusinessException(PaymentErrorCode.PAYMENT_SESSION_INVALID);
            return orderNumber;
        } catch (DataAccessException exception) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_SESSION_UNAVAILABLE);
        }
    }

    public void requireAllowedOrigin(String origin) {
        URI base = requirePublicBaseUri();
        String expected = originOf(base);
        if (origin == null || !expected.equalsIgnoreCase(origin)) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORIGIN_REJECTED);
        }
    }

    public boolean isCookieSecure() {
        return properties.sessionCookieSecure();
    }

    public String redirectUrl(String path) {
        URI base = requirePublicBaseUri();
        return base.toString().replaceAll("/+$", "") + "/" + path.replaceAll("^/+", "");
    }

    private URI requirePublicBaseUri() {
        String value = properties.publicBaseUrl();
        if (value == null || value.isBlank()) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_NOT_CONFIGURED);
        }
        try {
            URI uri = URI.create(value.trim());
            boolean localHttp = "http".equalsIgnoreCase(uri.getScheme())
                    && ("localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost()));
            if (!"https".equalsIgnoreCase(uri.getScheme()) && !localHttp) throw new IllegalArgumentException();
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException();
            }
            return uri;
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_NOT_CONFIGURED);
        }
    }

    private String originOf(URI uri) {
        return uri.getScheme() + "://" + uri.getRawAuthority();
    }

    private String newSessionToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public record IssuedQr(String paymentUrl, Instant expiresAt) {
    }

    public record IssuedMobileSession(String sessionId, String orderNumber, Instant expiresAt) {
    }
}
