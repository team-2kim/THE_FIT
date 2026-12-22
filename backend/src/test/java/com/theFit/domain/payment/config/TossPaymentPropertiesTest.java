package com.theFit.domain.payment.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TossPaymentPropertiesTest {
    @Test
    void defaultsPaymentReadTimeoutToTheProviderRecommendedSixtySeconds() {
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", null, null, null, null, null,
                0, 0, 0, null, false, null, null);

        assertEquals(Duration.ofSeconds(60), properties.readTimeout());
    }
}
