package com.theFit.domain.order.model.dto;

import java.util.List;

public record OrderHistoryResponse(
        List<OrderHistoryEntry> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
}
