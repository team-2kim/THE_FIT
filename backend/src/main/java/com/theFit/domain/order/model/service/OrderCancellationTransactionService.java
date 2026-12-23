package com.theFit.domain.order.model.service;

import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dao.DeliveryDao;
import com.theFit.domain.order.model.dao.OrderCancellationDao;
import com.theFit.domain.order.model.dao.OrderDao;
import com.theFit.domain.order.model.dto.CancellationStatus;
import com.theFit.domain.order.model.dto.CancellationType;
import com.theFit.domain.order.model.dto.Delivery;
import com.theFit.domain.order.model.dto.DeliveryStatus;
import com.theFit.domain.order.model.dto.OrderCancellation;
import com.theFit.domain.order.model.dto.OrderHeader;
import com.theFit.domain.order.model.dto.OrderItemView;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.payment.model.dao.PaymentDao;
import com.theFit.domain.payment.model.dto.PaymentRecord;
import com.theFit.domain.payment.model.dto.PaymentStatus;
import com.theFit.domain.payment.model.dto.TossCancelResponse;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderCancellationTransactionService {
    private final OrderDao orderDao;
    private final PaymentDao paymentDao;
    private final DeliveryDao deliveryDao;
    private final OrderCancellationDao cancellationDao;

    /** Lock order: order, payment, delivery, cancellation, order items, option IDs ascending. */
    @Transactional
    public CancellationStart begin(Long memberId, String orderNumber, String requestId, String reason) {
        OrderHeader order = orderDao.findByMemberAndOrderNumberForUpdate(memberId, orderNumber);
        if (order == null) throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);

        PaymentRecord payment = paymentDao.findLatestByOrderIdForUpdate(order.getOrderId());
        Delivery delivery = deliveryDao.findByOrderIdForUpdate(order.getOrderId());

        OrderCancellation prior = cancellationDao.findByOrderAndRequestForUpdate(order.getOrderId(), requestId);
        if (prior != null) {
            if (!prior.getCancellationReason().equals(reason)) {
                throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_REQUEST_CONFLICT);
            }
            return new CancellationStart(prior, order.getOrderStatus(), false, true);
        }
        OrderCancellation active = cancellationDao.findActiveByOrderForUpdate(order.getOrderId());
        if (active != null) return new CancellationStart(active, order.getOrderStatus(), false, true);
        if (order.getOrderStatus() == OrderStatus.CANCELED) {
            throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_ALLOWED);
        }

        boolean unpaid = order.getOrderStatus() == OrderStatus.PENDING_PAYMENT;
        if (unpaid) {
            if (payment != null && payment.getPaymentStatus() != PaymentStatus.READY) {
                throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_ALLOWED);
            }
            OrderCancellation cancellation = newRecord(order, payment, requestId, reason,
                    CancellationType.UNPAID, 0);
            insert(cancellation);
            if (orderDao.markCanceled(order.getOrderId()) != 1) {
                throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_ALLOWED);
            }
            paymentDao.markReadyCanceledForOrder(order.getOrderId());
            restoreStock(order.getOrderId());
            if (cancellationDao.completeUnpaid(cancellation.getOrderCancellationId()) != 1) {
                throw new BusinessException(OrderErrorCode.ORDER_STATE_CONFLICT);
            }
            cancellation.setCancellationStatus(CancellationStatus.COMPLETED);
            return new CancellationStart(cancellation, OrderStatus.CANCELED, false, false);
        }

        if (order.getOrderStatus() != OrderStatus.PAID || payment == null
                || payment.getPaymentStatus() != PaymentStatus.DONE
                || !order.getTotalAmount().equals(payment.getAmount())
                || delivery == null || delivery.getDeliveryStatus() != DeliveryStatus.PREPARING
                || delivery.getShippedAt() != null) {
            throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_ALLOWED);
        }
        OrderCancellation cancellation = newRecord(order, payment, requestId, reason,
                CancellationType.PAID, payment.getAmount());
        insert(cancellation);
        if (orderDao.markCancelPending(order.getOrderId()) != 1) {
            throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_ALLOWED);
        }
        cancellation.setPaymentKey(payment.getPaymentKey());
        cancellation.setPgOrderId(payment.getPgOrderId());
        cancellation.setPaymentAmount(payment.getAmount());
        cancellation.setPaymentStatus(payment.getPaymentStatus());
        cancellation.setOrderNumber(order.getOrderNumber());
        order.setOrderStatus(OrderStatus.CANCEL_PENDING);
        return new CancellationStart(cancellation, OrderStatus.CANCEL_PENDING, true, false);
    }

    @Transactional
    public void completePaid(Long cancellationId, TossPaymentResponse response, String transactionKey,
                             LocalDateTime canceledAt) {
        OrderCancellation discovered = cancellationDao.findById(cancellationId);
        if (discovered == null) throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_FOUND);
        OrderHeader order = orderDao.findByIdForUpdate(discovered.getOrderId());
        PaymentRecord payment = discovered.getPaymentId() == null ? null
                : paymentDao.findByIdForUpdate(discovered.getPaymentId());
        Delivery delivery = deliveryDao.findByOrderIdForUpdate(discovered.getOrderId());
        OrderCancellation cancellation = cancellationDao.findByIdForUpdate(cancellationId);
        if (cancellation == null || order == null || payment == null) {
            throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_FOUND);
        }
        if (cancellation.getCancellationStatus() == CancellationStatus.COMPLETED
                && order.getOrderStatus() == OrderStatus.CANCELED) return;
        if (cancellation.getCancellationStatus() != CancellationStatus.PROCESSING
                && cancellation.getCancellationStatus() != CancellationStatus.UNKNOWN) {
            throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_ALLOWED);
        }
        if (order.getOrderStatus() != OrderStatus.CANCEL_PENDING || payment.getPaymentStatus() != PaymentStatus.DONE
                || !payment.getAmount().equals(order.getTotalAmount()) || delivery == null
                || delivery.getDeliveryStatus() != DeliveryStatus.PREPARING || delivery.getShippedAt() != null) {
            throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_ALLOWED);
        }

        List<OrderItemView> items = orderDao.findItemsForUpdate(order.getOrderId()).stream()
                .sorted(Comparator.comparing(OrderItemView::getProductOptionId)).toList();
        if (paymentDao.markCanceled(payment.getPaymentId(), canceledAt) != 1
                || deliveryDao.markCanceled(order.getOrderId()) != 1
                || orderDao.completeCancelPending(order.getOrderId()) != 1) {
            throw new BusinessException(OrderErrorCode.ORDER_STATE_CONFLICT);
        }
        restoreStock(items);
        if (cancellationDao.completePaid(cancellationId, transactionKey) != 1) {
            throw new BusinessException(OrderErrorCode.ORDER_STATE_CONFLICT);
        }
    }

    @Transactional
    public void markUnknown(Long cancellationId, String code, String safeMessage) {
        OrderCancellation cancellation = cancellationDao.findById(cancellationId);
        if (cancellation == null) return;
        OrderHeader order = orderDao.findByIdForUpdate(cancellation.getOrderId());
        if (order == null || order.getOrderStatus() != OrderStatus.CANCEL_PENDING) return;
        paymentDao.findByIdForUpdate(cancellation.getPaymentId());
        deliveryDao.findByOrderIdForUpdate(cancellation.getOrderId());
        cancellationDao.findByIdForUpdate(cancellationId);
        cancellationDao.markUnknown(cancellationId, safeCode(code), safeMessage(safeMessage));
    }

    @Transactional
    public void markFailed(Long cancellationId, String code, String safeMessage) {
        OrderCancellation cancellation = cancellationDao.findById(cancellationId);
        if (cancellation == null) return;
        OrderHeader order = orderDao.findByIdForUpdate(cancellation.getOrderId());
        if (order == null) return;
        paymentDao.findByIdForUpdate(cancellation.getPaymentId());
        deliveryDao.findByOrderIdForUpdate(cancellation.getOrderId());
        OrderCancellation locked = cancellationDao.findByIdForUpdate(cancellationId);
        if (locked == null || (locked.getCancellationStatus() != CancellationStatus.PROCESSING
                && locked.getCancellationStatus() != CancellationStatus.UNKNOWN)) return;
        if (order.getOrderStatus() == OrderStatus.CANCEL_PENDING) {
            orderDao.restoreOrderStatus(order.getOrderId(), locked.getPreviousOrderStatus().name());
        }
        cancellationDao.markFailed(cancellationId, safeCode(code), safeMessage(safeMessage));
    }

    @Transactional(readOnly = true)
    public OrderCancellation findForReconciliation(Long cancellationId) {
        return cancellationDao.findById(cancellationId);
    }

    @Transactional
    public boolean claimForReconciliation(Long cancellationId, long staleSeconds, int maxAttempts) {
        return cancellationDao.claimForReconciliation(cancellationId, staleSeconds, maxAttempts) == 1;
    }

    @Transactional
    public void touchManualReview(Long cancellationId) {
        cancellationDao.touchManualReview(cancellationId);
    }

    @Transactional(readOnly = true)
    public OrderCancellation findLatest(Long memberId, String orderNumber) {
        OrderHeader order = orderDao.findByMemberAndOrderNumber(memberId, orderNumber);
        if (order == null) throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        return cancellationDao.findLatestByOrder(order.getOrderId());
    }

    @Transactional(readOnly = true)
    public List<Long> findReconciliationCandidates(long staleSeconds, int limit, int maxAttempts) {
        return cancellationDao.findReconciliationCandidates(staleSeconds, limit, maxAttempts);
    }

    @Transactional(readOnly = true)
    public List<Long> findManualReviewIds(long staleSeconds, int limit, int maxAttempts) {
        return cancellationDao.findManualReviewIds(staleSeconds, limit, maxAttempts);
    }

    private OrderCancellation newRecord(OrderHeader order, PaymentRecord payment, String requestId,
                                        String reason, CancellationType type, int amount) {
        OrderCancellation cancellation = new OrderCancellation();
        cancellation.setOrderId(order.getOrderId());
        cancellation.setOrderNumber(order.getOrderNumber());
        cancellation.setPaymentId(type == CancellationType.PAID ? payment.getPaymentId() : null);
        cancellation.setCancellationRequestId(requestId);
        cancellation.setPgIdempotencyKey("THEFIT_CANCEL_" + java.util.UUID.randomUUID());
        cancellation.setCancellationType(type);
        cancellation.setCancellationReason(reason);
        cancellation.setCancellationStatus(CancellationStatus.PROCESSING);
        cancellation.setCancelAmount(amount);
        cancellation.setPreviousOrderStatus(order.getOrderStatus());
        if (payment != null && type == CancellationType.PAID) {
            cancellation.setPaymentKey(payment.getPaymentKey());
            cancellation.setPgOrderId(payment.getPgOrderId());
            cancellation.setPaymentAmount(payment.getAmount());
            cancellation.setPaymentStatus(payment.getPaymentStatus());
        }
        return cancellation;
    }

    private void insert(OrderCancellation cancellation) {
        if (cancellationDao.insert(cancellation) != 1) {
            throw new BusinessException(OrderErrorCode.ORDER_STATE_CONFLICT);
        }
    }

    private void restoreStock(Long orderId) {
        List<OrderItemView> items = orderDao.findItemsForUpdate(orderId).stream()
                .sorted(Comparator.comparing(OrderItemView::getProductOptionId)).toList();
        restoreStock(items);
    }

    private void restoreStock(List<OrderItemView> items) {
        for (OrderItemView item : items) {
            if (orderDao.incrementOptionStockIfSafe(item.getProductOptionId(), item.getQuantity()) != 1) {
                throw new BusinessException(OrderErrorCode.ORDER_INVENTORY_RESTORE_OVERFLOW);
            }
        }
    }

    private String safeCode(String value) {
        return value != null && value.matches("[A-Z0-9_]{1,100}") ? value : "CANCELLATION_UNRESOLVED";
    }

    private String safeMessage(String value) {
        return value == null || value.isBlank() ? "취소 결과를 확인하고 있습니다." : value.substring(0, Math.min(value.length(), 500));
    }

    public record CancellationStart(OrderCancellation cancellation, OrderStatus orderStatus,
                                    boolean callProvider, boolean replayed) {
    }
}
