package com.theFit.domain.order.model.service;

import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;

final class OrderRequestFingerprint {

    private OrderRequestFingerprint() {
    }

    static String create(OrderCreateRequest request) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, "type", request.orderType().name());
        if (request.cartItemIds() != null) {
            request.cartItemIds().stream().sorted().forEach(id -> append(canonical, "cartItemId", id.toString()));
        }
        if (request.items() != null) {
            request.items().stream()
                    .sorted(Comparator.comparing(OrderItemRequest::productOptionId))
                    .forEach(item -> {
                        append(canonical, "productOptionId", item.productOptionId().toString());
                        append(canonical, "quantity", item.quantity().toString());
                    });
        }
        append(canonical, "addressId", request.addressId().toString());
        String deliveryRequest = request.deliveryRequest() == null || request.deliveryRequest().isBlank()
                ? ""
                : request.deliveryRequest().trim();
        append(canonical, "deliveryRequest", deliveryRequest);
        append(canonical, "expectedTotalAmount", request.expectedTotalAmount().toString());

        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", exception);
        }
    }

    private static void append(StringBuilder target, String key, String value) {
        target.append(key).append(':').append(value.length()).append(':').append(value).append('|');
    }
}
