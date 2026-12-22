package com.theFit.domain.order.model.service;

import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderCreateResponse;
import com.theFit.domain.order.model.dto.OrderCreateResult;
import com.theFit.domain.order.model.dto.OrderDetailResponse;
import com.theFit.domain.order.model.dto.OrderPreviewRequest;
import com.theFit.domain.order.model.dto.OrderPreviewResponse;
import com.theFit.domain.order.model.dto.OrderStatusResponse;

public interface OrderService {

    OrderPreviewResponse preview(Long memberId, OrderPreviewRequest request);

    OrderCreateResult create(Long memberId, OrderCreateRequest request);

    OrderCreateResponse getByRequestId(Long memberId, String orderRequestId);

    OrderDetailResponse getOrder(Long memberId, String orderNumber);

    OrderStatusResponse getStatus(Long memberId, String orderNumber);
}
