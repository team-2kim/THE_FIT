package com.theFit.domain.order.model.service;

import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderCreateResponse;
import com.theFit.domain.order.model.dto.OrderCreateResult;
import com.theFit.domain.order.model.dto.OrderDetailResponse;
import com.theFit.domain.order.model.dto.OrderPreviewRequest;
import com.theFit.domain.order.model.dto.OrderPreviewResponse;
import com.theFit.domain.order.model.dto.OrderStatusResponse;
import com.theFit.domain.order.model.dto.OrderHistoryResponse;
import com.theFit.domain.order.model.dto.OrderDeliveryResponse;

import java.time.LocalDate;

public interface OrderService {

    OrderPreviewResponse preview(Long memberId, OrderPreviewRequest request);

    OrderCreateResult create(Long memberId, OrderCreateRequest request);

    OrderCreateResponse getByRequestId(Long memberId, String orderRequestId);

    OrderDetailResponse getOrder(Long memberId, String orderNumber);

    OrderStatusResponse getStatus(Long memberId, String orderNumber);

    OrderHistoryResponse listOrders(Long memberId, int page, int size, String status,
                                    LocalDate startDate, LocalDate endDate);

    OrderDeliveryResponse getDelivery(Long memberId, String orderNumber);
}
