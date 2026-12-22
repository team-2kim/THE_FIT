package com.theFit.domain.order.model.dto;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class OrderRequestRules {

    public static final int MAX_ITEMS = 50;

    private OrderRequestRules() {
    }

    public static boolean validSelection(
            OrderType orderType,
            List<Long> cartItemIds,
            List<OrderItemRequest> items
    ) {
        if (orderType == null) return false;
        if (orderType == OrderType.CART) {
            return validCartIds(cartItemIds) && items == null;
        }
        return cartItemIds == null && validDirectItems(items);
    }

    private static boolean validCartIds(List<Long> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > MAX_ITEMS) return false;
        Set<Long> seen = new HashSet<>();
        for (Long id : ids) {
            if (id == null || id <= 0 || !seen.add(id)) return false;
        }
        return true;
    }

    private static boolean validDirectItems(List<OrderItemRequest> items) {
        if (items == null || items.isEmpty() || items.size() > MAX_ITEMS) return false;
        Set<Long> seen = new HashSet<>();
        for (OrderItemRequest item : items) {
            if (item == null || item.productOptionId() == null || item.productOptionId() <= 0
                    || item.quantity() == null || item.quantity() <= 0
                    || !seen.add(item.productOptionId())) {
                return false;
            }
        }
        return true;
    }
}
