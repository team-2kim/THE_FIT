package com.theFit.domain.order.model.service;

import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OrderRequestFingerprintTest {

    @Test
    @DisplayName("요청 항목 순서 및 배송 요청 양끝 공백은 fingerprint를 바꾸지 않음")
    void normalizesUnorderedSelectionsAndDeliveryWhitespace() {
        String id = UUID.randomUUID().toString();
        OrderCreateRequest first = new OrderCreateRequest(id, OrderType.DIRECT, null,
                List.of(new OrderItemRequest(2L, 1), new OrderItemRequest(1L, 3)),
                9L, " 문 앞 ", 50000);
        OrderCreateRequest second = new OrderCreateRequest(id, OrderType.DIRECT, null,
                List.of(new OrderItemRequest(1L, 3), new OrderItemRequest(2L, 1)),
                9L, "문 앞", 50000);

        assertEquals(OrderRequestFingerprint.create(first), OrderRequestFingerprint.create(second));
    }

    @Test
    @DisplayName("주소, 수량, 예상 금액 변경은 fingerprint를 바꿈")
    void fingerprintsMaterialRequestChanges() {
        String id = UUID.randomUUID().toString();
        OrderCreateRequest first = new OrderCreateRequest(id, OrderType.DIRECT, null,
                List.of(new OrderItemRequest(1L, 1)), 9L, null, 10000);
        OrderCreateRequest changed = new OrderCreateRequest(id, OrderType.DIRECT, null,
                List.of(new OrderItemRequest(1L, 1)), 10L, null, 10000);

        assertNotEquals(OrderRequestFingerprint.create(first), OrderRequestFingerprint.create(changed));
    }
}
