package com.theFit.domain.order.model.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Interprets the order DATETIME columns as UTC. MySQL DATETIME and MyBatis LocalDateTime
 * carry no zone, so the database session timezone must remain UTC and is applied explicitly here.
 */
public final class OrderUtcTime {

    private OrderUtcTime() {
    }

    public static Instant fromDatabaseUtc(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
