package com.theFit.domain.order.model.dto;

import java.util.List;

public record OrderPreviewResponse(
        List<OrderPreviewItemResponse> items,
        Integer totalProductAmount,
        Integer shippingFee,
        Integer totalAmount,
        OrderAddressSnapshot defaultAddress
) {
}
