package com.theFit.domain.order.model.dto;

import lombok.Data;
import com.theFit.domain.payment.model.dto.PaymentStatus;

import java.time.LocalDateTime;

@Data
public class OrderCancellation {
    private Long orderCancellationId;
    private Long orderId;
    private String orderNumber;
    private Long paymentId;
    private String cancellationRequestId;
    private String pgIdempotencyKey;
    private CancellationType cancellationType;
    private String cancellationReason;
    private CancellationStatus cancellationStatus;
    private Integer cancelAmount;
    private OrderStatus previousOrderStatus;
    private String pgTransactionKey;
    private String failureCode;
    private String failureMessage;
    private Integer reconciliationAttempts;
    private LocalDateTime requestedAt;
    private LocalDateTime completedAt;
    private LocalDateTime failedAt;
    private String paymentKey;
    private String pgOrderId;
    private Integer paymentAmount;
    private PaymentStatus paymentStatus;
}
