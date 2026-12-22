package com.theFit.domain.payment.model.service;

import com.theFit.domain.order.model.dao.OrderDao;
import com.theFit.domain.order.model.dao.DeliveryDao;
import com.theFit.domain.order.model.dto.OrderHeader;
import com.theFit.domain.order.model.dto.OrderItemView;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.domain.order.model.dto.OrderUtcTime;
import com.theFit.domain.payment.exception.PaymentErrorCode;
import com.theFit.domain.payment.model.dao.PaymentDao;
import com.theFit.domain.payment.model.dto.PaymentRecord;
import com.theFit.domain.payment.model.dto.PaymentStatus;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentTransactionService {
    private final OrderDao orderDao;
    private final DeliveryDao deliveryDao;
    private final PaymentDao paymentDao;

    @Transactional
    public PreparedPayment prepare(Long memberId, String sessionOrderNumber, String requestedOrderNumber) {
        OrderHeader order;
        if (memberId != null) {
            if (requestedOrderNumber == null || requestedOrderNumber.isBlank()) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
            }
            if (sessionOrderNumber != null && !sessionOrderNumber.equals(requestedOrderNumber)) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
            }
            order = orderDao.findByMemberAndOrderNumberForUpdate(memberId, requestedOrderNumber);
        } else {
            order = orderDao.findByOrderNumberForUpdate(sessionOrderNumber);
            if (order != null && !order.getOrderNumber().equals(sessionOrderNumber)) {
                order = null;
            }
        }
        if (order == null) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
        requirePendingAndNotExpired(order);
        if (order.getTotalAmount() == null || order.getTotalAmount() <= 0) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
        }

        PaymentRecord payment = paymentDao.findActiveByOrderIdForUpdate(order.getOrderId());
        if (payment != null) {
            if (payment.getPaymentStatus() != PaymentStatus.READY) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_ALREADY_PROCESSING);
            }
            if (!payment.getAmount().equals(order.getTotalAmount())) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
            }
            return new PreparedPayment(payment, order, orderDao.findItemsByOrderId(order.getOrderId()));
        }

        PaymentRecord newPayment = new PaymentRecord();
        newPayment.setOrderId(order.getOrderId());
        newPayment.setPaymentRequestId(UUID.randomUUID().toString());
        newPayment.setPgOrderId("TFPG_" + UUID.randomUUID().toString().replace("-", ""));
        newPayment.setAmount(order.getTotalAmount());
        if (paymentDao.insert(newPayment) != 1) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_STATE_CONFLICT);
        PaymentRecord inserted = paymentDao.findByIdForUpdate(newPayment.getPaymentId());
        return new PreparedPayment(inserted, order, orderDao.findItemsByOrderId(order.getOrderId()));
    }

    @Transactional
    public ConfirmStart beginConfirmation(Long memberId, String sessionOrderNumber, String pgOrderId,
                                          String paymentKey, Integer requestedAmount) {
        PaymentRecord discovered = paymentDao.findByPgOrderId(pgOrderId);
        if (discovered == null) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);

        // Lock order before payment, matching expiration and every payment transition.
        OrderHeader order = orderDao.findByIdForUpdate(discovered.getOrderId());
        PaymentRecord payment = paymentDao.findByIdForUpdate(discovered.getPaymentId());
        if (order == null || payment == null) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
        if (memberId != null) {
            if (!memberId.equals(order.getMemberId())) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
            if (sessionOrderNumber != null && !sessionOrderNumber.equals(order.getOrderNumber())) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
            }
        } else if (sessionOrderNumber == null || !sessionOrderNumber.equals(order.getOrderNumber())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
        }
        if (!payment.getPgOrderId().equals(pgOrderId)) throw new BusinessException(PaymentErrorCode.PAYMENT_REQUEST_MISMATCH);
        if (!payment.getAmount().equals(requestedAmount) || !order.getTotalAmount().equals(requestedAmount)
                || !payment.getAmount().equals(order.getTotalAmount())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
        }
        if (payment.getPaymentStatus() == PaymentStatus.DONE) {
            if (!paymentKey.equals(payment.getPaymentKey())) throw new BusinessException(PaymentErrorCode.PAYMENT_REQUEST_MISMATCH);
            return new ConfirmStart(payment, order, true, false);
        }
        if (payment.getPaymentStatus() == PaymentStatus.PROCESSING || payment.getPaymentStatus() == PaymentStatus.UNKNOWN) {
            if (payment.getPaymentKey() != null && !paymentKey.equals(payment.getPaymentKey())) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_REQUEST_MISMATCH);
            }
            return new ConfirmStart(payment, order, false, true);
        }
        if (payment.getPaymentStatus() != PaymentStatus.READY || order.getOrderStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_STATE_CONFLICT);
        }
        requirePendingAndNotExpired(order);
        if (orderDao.beginPaymentProcessing(order.getOrderId()) != 1) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_EXPIRED);
        }
        if (paymentDao.markProcessing(payment.getPaymentId(), paymentKey) != 1) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ALREADY_PROCESSING);
        }
        payment.setPaymentKey(paymentKey);
        payment.setPaymentStatus(PaymentStatus.PROCESSING);
        order.setOrderStatus(OrderStatus.PAYMENT_PROCESSING);
        return new ConfirmStart(payment, order, false, false);
    }

    @Transactional
    public void markUnknown(Long paymentId) {
        PaymentRecord discovered = paymentDao.findById(paymentId);
        if (discovered == null) return;
        OrderHeader order = orderDao.findByIdForUpdate(discovered.getOrderId());
        PaymentRecord current = paymentDao.findByIdForUpdate(paymentId);
        if (order == null || current == null || order.getOrderStatus() != OrderStatus.PAYMENT_PROCESSING) return;
        paymentDao.markUnknown(paymentId);
    }

    @Transactional
    public PaymentRecord findForReconciliation(Long paymentId) {
        return paymentDao.findById(paymentId);
    }

    @Transactional
    public void incrementReconciliationAttempts(Long paymentId) {
        paymentDao.incrementReconciliationAttempts(paymentId);
    }

    @Transactional
    public void touchManualReview(Long paymentId) {
        paymentDao.touchManualReview(paymentId);
    }

    @Transactional
    public PaymentConfirmState completeSuccess(Long paymentId, TossPaymentResponse response) {
        PaymentRecord discovered = paymentDao.findById(paymentId);
        if (discovered == null) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
        OrderHeader order = orderDao.findByIdForUpdate(discovered.getOrderId());
        PaymentRecord payment = paymentDao.findByIdForUpdate(paymentId);
        if (payment == null || order == null) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
        if (payment.getPaymentStatus() == PaymentStatus.DONE && order.getOrderStatus() == OrderStatus.PAID) {
            deliveryDao.insertPreparingIfAbsent(order.getOrderId());
            return state(order, payment);
        }
        if (payment.getPaymentStatus() != PaymentStatus.PROCESSING && payment.getPaymentStatus() != PaymentStatus.UNKNOWN) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_STATE_CONFLICT);
        }
        if (order.getOrderStatus() != OrderStatus.PAYMENT_PROCESSING
                || !payment.getPaymentKey().equals(response.paymentKey())
                || !payment.getPgOrderId().equals(response.orderId())
                || !payment.getAmount().equals(response.totalAmount())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_REQUEST_MISMATCH);
        }

        LocalDateTime approvedAt = response.approvedAt() == null
                ? LocalDateTime.now(ZoneOffset.UTC)
                : LocalDateTime.ofInstant(response.approvedAt().toInstant(), ZoneOffset.UTC);
        if (paymentDao.markDone(paymentId, response.method(), approvedAt) != 1
                || orderDao.markPaid(order.getOrderId()) != 1) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_STATE_CONFLICT);
        }
        deliveryDao.insertPreparingIfAbsent(order.getOrderId());

        if (order.getOrderType() == OrderType.CART) {
            List<OrderItemView> items = orderDao.findItemsForUpdate(order.getOrderId()).stream()
                    .sorted(Comparator.comparing(OrderItemView::getProductOptionId))
                    .toList();
            for (OrderItemView item : items) {
                if (item.getSourceCartItemId() != null) {
                    orderDao.deleteCartItemIfOrderSnapshotMatches(
                            order.getMemberId(), item.getSourceCartItemId(), item.getProductOptionId(), item.getQuantity()
                    );
                }
            }
        }
        OrderHeader paidOrder = orderDao.findByIdForUpdate(order.getOrderId());
        PaymentRecord paidPayment = paymentDao.findByIdForUpdate(paymentId);
        return state(paidOrder, paidPayment);
    }

    @Transactional
    public PaymentConfirmState completeFailure(Long paymentId, String failureCode, String failureMessage) {
        PaymentRecord discovered = paymentDao.findById(paymentId);
        if (discovered == null) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
        OrderHeader order = orderDao.findByIdForUpdate(discovered.getOrderId());
        PaymentRecord payment = paymentDao.findByIdForUpdate(paymentId);
        if (payment == null || order == null) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
        if (payment.getPaymentStatus() == PaymentStatus.FAILED && order.getOrderStatus() == OrderStatus.PAYMENT_FAILED) {
            return state(order, payment);
        }
        if (payment.getPaymentStatus() != PaymentStatus.PROCESSING && payment.getPaymentStatus() != PaymentStatus.UNKNOWN) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_STATE_CONFLICT);
        }
        if (order.getOrderStatus() != OrderStatus.PAYMENT_PROCESSING) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_STATE_CONFLICT);
        }

        List<OrderItemView> items = orderDao.findItemsForUpdate(order.getOrderId()).stream()
                .sorted(Comparator.comparing(OrderItemView::getProductOptionId))
                .toList();
        if (orderDao.markPaymentFailed(order.getOrderId()) != 1
                || paymentDao.markFailed(paymentId, safeCode(failureCode), safeMessage(failureMessage)) != 1) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_STATE_CONFLICT);
        }
        for (OrderItemView item : items) {
            if (orderDao.incrementOptionStockIfSafe(item.getProductOptionId(), item.getQuantity()) != 1) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_RESTORE_OVERFLOW);
            }
        }
        order.setOrderStatus(OrderStatus.PAYMENT_FAILED);
        payment.setPaymentStatus(PaymentStatus.FAILED);
        return state(order, payment);
    }

    public String findOrderName(List<OrderItemView> items) {
        if (items == null || items.isEmpty()) return "THE FIT 주문";
        String name = items.getFirst().getProductName();
        if (items.size() > 1) name += " 외 " + (items.size() - 1) + "건";
        return name.length() <= 100 ? name : name.substring(0, 100);
    }

    private void requirePendingAndNotExpired(OrderHeader order) {
        if (order.getOrderStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_STATE_CONFLICT);
        }
        Instant expiresAt = OrderUtcTime.fromDatabaseUtc(order.getPaymentExpiresAt());
        if (expiresAt == null || !expiresAt.isAfter(Instant.now())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_EXPIRED);
        }
    }

    private PaymentConfirmState state(OrderHeader order, PaymentRecord payment) {
        Instant paidAt = OrderUtcTime.fromDatabaseUtc(order.getPaidAt());
        return new PaymentConfirmState(order.getOrderNumber(), order.getOrderStatus(), payment.getPaymentStatus(),
                payment.getAmount(), paidAt);
    }

    private String safeCode(String code) {
        if (code == null || !code.matches("[A-Z0-9_]{1,100}")) return "PAYMENT_REJECTED";
        return code;
    }

    private String safeMessage(String message) {
        if (message == null || message.isBlank()) return "결제가 승인되지 않았습니다.";
        return message.length() <= 500 ? message : message.substring(0, 500);
    }

    public record PreparedPayment(PaymentRecord payment, OrderHeader order, List<OrderItemView> items) {
    }

    public record ConfirmStart(PaymentRecord payment, OrderHeader order, boolean alreadyDone, boolean alreadyProcessing) {
    }

    public record PaymentConfirmState(String orderNumber, OrderStatus orderStatus, PaymentStatus paymentStatus,
                                      int amount, Instant paidAt) {
    }
}
