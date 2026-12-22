package com.theFit.domain.order.model.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OrderUtcTimeTest {

    @Test
    @DisplayName("UTC DATETIME 해석은 JVM 기본 시간대가 UTC 또는 서울이어도 동일한 Instant")
    void databaseUtcMappingDoesNotDependOnJvmDefaultZone() {
        TimeZone original = TimeZone.getDefault();
        LocalDateTime databaseValue = LocalDateTime.parse("2026-12-22T05:11:17");
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            Instant utcJvmValue = OrderUtcTime.fromDatabaseUtc(databaseValue);

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
            Instant seoulJvmValue = OrderUtcTime.fromDatabaseUtc(databaseValue);

            assertEquals(Instant.parse("2026-12-22T05:11:17Z"), utcJvmValue);
            assertEquals(utcJvmValue, seoulJvmValue);
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    @DisplayName("DB NULL paidAt은 null로 보존")
    void nullDatabaseDateRemainsNull() {
        assertNull(OrderUtcTime.fromDatabaseUtc(null));
    }
}
