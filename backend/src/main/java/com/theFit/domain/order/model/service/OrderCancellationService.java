package com.theFit.domain.order.model.service;

import com.theFit.domain.order.model.dto.OrderCancelRequest;
import com.theFit.domain.order.model.dto.OrderCancellationResponse;

public interface OrderCancellationService {
    OrderCancellationResponse cancel(Long memberId, String orderNumber, OrderCancelRequest request);
    OrderCancellationResponse getCancellation(Long memberId, String orderNumber);
}
