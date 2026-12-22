package com.theFit.domain.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.payment")
public record TossPaymentProperties(
        String tossSecretKey,
        String publicBaseUrl,
        Duration qrTtl,
        Duration mobileSessionTtl,
        Duration qrIssueCooldown,
        Duration reconciliationInterval,
        Duration reconciliationStaleAfter,
        int reconciliationBatchSize,
        int maxReconciliationAttempts,
        int confirmRetryThreshold,
        String expectedApiVersion,
        boolean sessionCookieSecure,
        Duration connectTimeout,
        Duration readTimeout
) {
    public TossPaymentProperties {
        qrTtl = qrTtl == null ? Duration.ofSeconds(300) : qrTtl;
        mobileSessionTtl = mobileSessionTtl == null ? Duration.ofMinutes(15) : mobileSessionTtl;
        qrIssueCooldown = qrIssueCooldown == null ? Duration.ofSeconds(5) : qrIssueCooldown;
        reconciliationInterval = reconciliationInterval == null ? Duration.ofSeconds(30) : reconciliationInterval;
        reconciliationStaleAfter = reconciliationStaleAfter == null ? Duration.ofSeconds(60) : reconciliationStaleAfter;
        reconciliationBatchSize = reconciliationBatchSize <= 0 ? 100 : reconciliationBatchSize;
        maxReconciliationAttempts = maxReconciliationAttempts <= 0 ? 10 : maxReconciliationAttempts;
        confirmRetryThreshold = confirmRetryThreshold <= 0 ? 2 : confirmRetryThreshold;
        expectedApiVersion = expectedApiVersion == null || expectedApiVersion.isBlank()
                ? "2024-06-01" : expectedApiVersion;
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(3) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(60) : readTimeout;
    }
}
