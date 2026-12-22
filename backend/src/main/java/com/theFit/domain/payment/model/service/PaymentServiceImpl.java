package com.theFit.domain.payment.model.service;

import com.theFit.domain.order.model.dao.OrderDao;
import com.theFit.domain.order.model.dto.OrderHeader;
import com.theFit.domain.order.model.dto.OrderItemView;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.domain.order.model.dto.OrderUtcTime;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.domain.payment.client.TossPaymentClient;
import com.theFit.domain.payment.client.TossProviderException;
import com.theFit.domain.payment.config.TossPaymentProperties;
import com.theFit.domain.payment.exception.PaymentErrorCode;
import com.theFit.domain.payment.model.dao.PaymentDao;
import com.theFit.domain.payment.model.dto.*;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {
    private final OrderDao orderDao;
    private final PaymentDao paymentDao;
    private final PaymentSessionService sessionService;
    private final PaymentTransactionService transactionService;
    private final TossPaymentClient tossPaymentClient;
    private final TossPaymentProperties properties;
    private final ProductImageService productImageService;

    @Override
    public PaymentQrResponse issueQr(Long memberId, String orderNumber) {
        tossPaymentClient.validateConfigured();
        OrderHeader order = orderDao.findByMemberAndOrderNumber(memberId, orderNumber);
        if (order == null) throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND);
        requirePendingAndNotExpired(order);
        if (order.getTotalAmount() == null || order.getTotalAmount() <= 0) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
        }
        PaymentSessionService.IssuedQr issued = sessionService.issue(memberId, orderNumber,
                OrderUtcTime.fromDatabaseUtc(order.getPaymentExpiresAt()));
        return new PaymentQrResponse(orderNumber, issued.paymentUrl(), issued.expiresAt(),
                OrderUtcTime.fromDatabaseUtc(order.getPaymentExpiresAt()));
    }

    @Override
    public PaymentSessionService.IssuedMobileSession exchangeQr(String token) {
        tossPaymentClient.validateConfigured();
        String orderNumber = sessionService.findOrderNumberForQrToken(token);
        OrderHeader order = orderDao.findByOrderNumber(orderNumber);
        if (order == null) throw new BusinessException(PaymentErrorCode.PAYMENT_QR_INVALID);
        requirePendingAndNotExpired(order);
        return sessionService.exchange(token, orderNumber);
    }

    @Override
    public PaymentMobileResponse getMobileDetails(String sessionId) {
        String orderNumber = sessionService.resolveMobileOrderNumber(sessionId);
        OrderHeader order = requireSessionOrder(orderNumber);
        List<OrderItemView> items = orderDao.findItemsByOrderId(order.getOrderId());
        List<PaymentMobileItemResponse> responseItems = items.stream()
                .map(item -> new PaymentMobileItemResponse(
                        item.getProductName(),
                        resolveMobileImage(item.getImageKey()),
                        item.getColor(),
                        item.getSize(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getTotalPrice()
                ))
                .toList();
        return new PaymentMobileResponse(
                orderNumber,
                transactionService.findOrderName(items),
                order.getOrderStatus(),
                order.getTotalProductAmount(),
                order.getShippingFee(),
                order.getTotalAmount(),
                order.getTotalAmount(),
                "KRW",
                OrderUtcTime.fromDatabaseUtc(order.getPaymentExpiresAt()),
                OrderUtcTime.fromDatabaseUtc(order.getPaidAt()),
                responseItems
        );
    }

    private String resolveMobileImage(String imageKey) {
        try {
            return productImageService.resolveImageUrl(imageKey);
        } catch (RuntimeException exception) {
            // A snapshot image is optional and must never block the mobile payment flow.
            log.warn("Mobile payment item image URL unavailable; image omitted.");
            return null;
        }
    }

    @Override
    public PaymentMobileStatusResponse getMobileStatus(String sessionId) {
        String orderNumber = sessionService.resolveMobileOrderNumber(sessionId);
        OrderHeader order = requireSessionOrder(orderNumber);
        PaymentRecord latest = paymentDao.findLatestByOrderId(order.getOrderId());
        return new PaymentMobileStatusResponse(orderNumber, order.getOrderStatus(),
                latest == null ? null : latest.getPaymentStatus(), order.getTotalAmount(),
                OrderUtcTime.fromDatabaseUtc(order.getPaymentExpiresAt()), OrderUtcTime.fromDatabaseUtc(order.getPaidAt()));
    }

    @Override
    public PaymentPrepareResponse prepare(Long memberId, String sessionId, PaymentPrepareRequest request) {
        tossPaymentClient.validateConfigured();
        String sessionOrderNumber = memberId == null ? sessionService.resolveMobileOrderNumber(sessionId) : null;
        PaymentTransactionService.PreparedPayment prepared = transactionService.prepare(
                memberId, sessionOrderNumber, request == null ? null : request.orderNumber());
        String orderName = transactionService.findOrderName(prepared.items());
        return new PaymentPrepareResponse(prepared.payment().getPaymentRequestId(), prepared.payment().getPgOrderId(),
                orderName, prepared.payment().getAmount(), "KRW", "CARD",
                sessionService.redirectUrl("pay/success"), sessionService.redirectUrl("pay/fail"));
    }

    @Override
    public ConfirmOutcome confirm(Long memberId, String sessionId, PaymentConfirmRequest request) {
        tossPaymentClient.validateConfigured();
        String sessionOrderNumber = memberId == null ? sessionService.resolveMobileOrderNumber(sessionId) : null;
        if (memberId == null && sessionOrderNumber == null) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_SESSION_INVALID);
        }
        PaymentTransactionService.ConfirmStart start = transactionService.beginConfirmation(memberId,
                sessionOrderNumber, request.orderId(), request.paymentKey(), request.amount());
        PaymentTransactionService.PaymentConfirmState state;
        if (start.alreadyDone()) {
            state = new PaymentTransactionService.PaymentConfirmState(start.order().getOrderNumber(),
                    start.order().getOrderStatus(), start.payment().getPaymentStatus(), start.payment().getAmount(),
                    OrderUtcTime.fromDatabaseUtc(start.order().getPaidAt()));
            return new ConfirmOutcome(toResponse(state), false);
        }
        if (start.alreadyProcessing()) {
            return new ConfirmOutcome(toResponse(new PaymentTransactionService.PaymentConfirmState(
                    start.order().getOrderNumber(), start.order().getOrderStatus(), PaymentStatus.UNKNOWN,
                    start.payment().getAmount(), OrderUtcTime.fromDatabaseUtc(start.order().getPaidAt()))), true);
        }

        TossPaymentResponse pgResponse;
        try {
            pgResponse = tossPaymentClient.confirm(request.paymentKey(), request.orderId(), request.amount(),
                    start.payment().getPaymentRequestId());
        } catch (TossProviderException exception) {
            if (exception.isDefinitiveRejection()) {
                log.warn("Toss approval rejected: internalOrderId={} paymentId={} stage={} httpStatus={} tossCode={} " +
                                "exceptionClass={} reconciliationAttempt={} reason=definitive_provider_rejection",
                        start.order().getOrderId(), start.payment().getPaymentId(), exception.getOperation(),
                        exception.getStatusCode(), exception.getProviderCode(), exception.getExceptionClass(),
                        reconciliationAttempt(start.payment()));
                transactionService.completeFailure(start.payment().getPaymentId(), "TOSS_REQUEST_REJECTED",
                        "결제 승인 요청이 거절되었습니다.");
                throw new BusinessException(PaymentErrorCode.PAYMENT_FAILED);
            }
            preserveUnknown(start, exception.getOperation(), "provider_response_ambiguous", exception.getStatusCode(),
                    exception.getProviderCode(), exception.getExceptionClass());
            return pending(start);
        } catch (BusinessException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            preserveUnknown(start, "confirm", "unexpected_client_exception", 0, null,
                    exception.getClass().getSimpleName());
            return pending(start);
        }

        if (pgResponse == null) {
            preserveUnknown(start, "confirm", "empty_provider_response", 200, null, null);
            return pending(start);
        }
        if ("ABORTED".equals(pgResponse.status()) || "EXPIRED".equals(pgResponse.status())) {
            String mismatch = TossPaymentResponseValidator.terminalFailureMismatch(start.payment(), pgResponse,
                    properties.expectedApiVersion());
            if (mismatch != null) {
                preserveUnknown(start, "confirm-response-validation", mismatch, 200, null, null);
                return pending(start);
            }
            transactionService.completeFailure(start.payment().getPaymentId(), "TOSS_" + pgResponse.status(),
                    "결제가 완료되지 않았습니다.");
            throw new BusinessException(PaymentErrorCode.PAYMENT_FAILED);
        }
        if ("DONE".equals(pgResponse.status()) && !isValidSuccessfulResponse(start.payment(), pgResponse)) {
            preserveUnknown(start, "confirm", doneResponseMismatchReason(start.payment(), pgResponse), 200, null, null);
            return pending(start);
        }
        if (!isValidSuccessfulResponse(start.payment(), pgResponse)) {
            preserveUnknown(start, "confirm", pgResponse.status() == null
                    ? "provider_status_missing" : "nonterminal_or_unsupported_provider_status", 200, null, null);
            return pending(start);
        }
        try {
            state = transactionService.completeSuccess(start.payment().getPaymentId(), pgResponse);
        } catch (RuntimeException exception) {
            log.error("Toss approval succeeded but local commit failed: internalOrderId={} paymentId={} stage={} " +
                            "httpStatus=200 tossCode=none exceptionClass={} reconciliationAttempt={} " +
                            "unknownReason=local_approval_commit_failed",
                    start.order().getOrderId(), start.payment().getPaymentId(), "persist-approved-payment",
                    exception.getClass().getSimpleName(), reconciliationAttempt(start.payment()));
            transactionService.markUnknown(start.payment().getPaymentId());
            return pending(start);
        }
        return new ConfirmOutcome(toResponse(state), false);
    }

    private void preserveUnknown(PaymentTransactionService.ConfirmStart start, String step, String reason,
                                 int httpStatus, String tossCode, String exceptionClass) {
        log.warn("Toss approval result unresolved: internalOrderId={} paymentId={} stage={} httpStatus={} tossCode={} " +
                        "exceptionClass={} reconciliationAttempt={} unknownReason={}",
                start.order().getOrderId(), start.payment().getPaymentId(), step, httpStatus, tossCode,
                exceptionClass, reconciliationAttempt(start.payment()) + 1, reason);
        transactionService.markUnknown(start.payment().getPaymentId());
    }

    private int reconciliationAttempt(PaymentRecord payment) {
        return payment.getReconciliationAttempts() == null ? 0 : payment.getReconciliationAttempts();
    }

    private boolean isValidSuccessfulResponse(PaymentRecord payment, TossPaymentResponse response) {
        return "DONE".equals(response.status())
                && properties.expectedApiVersion().equals(response.version())
                && payment.getPaymentKey() != null && payment.getPaymentKey().equals(response.paymentKey())
                && payment.getPgOrderId().equals(response.orderId())
                && payment.getAmount().equals(response.totalAmount())
                && "KRW".equals(response.currency())
                && ("카드".equals(response.method()) || "간편결제".equals(response.method()));
    }

    private String doneResponseMismatchReason(PaymentRecord payment, TossPaymentResponse response) {
        if (!properties.expectedApiVersion().equals(response.version())) return "provider_api_version_mismatch";
        if (payment.getPaymentKey() == null || !payment.getPaymentKey().equals(response.paymentKey())) {
            return "payment_key_mismatch";
        }
        if (!payment.getPgOrderId().equals(response.orderId())) return "pg_order_id_mismatch";
        if (!payment.getAmount().equals(response.totalAmount())) return "payment_amount_mismatch";
        if (!"KRW".equals(response.currency())) return "payment_currency_mismatch";
        if (!"카드".equals(response.method()) && !"간편결제".equals(response.method())) {
            return "unsupported_payment_method";
        }
        return "provider_response_validation_mismatch";
    }

    private ConfirmOutcome pending(PaymentTransactionService.ConfirmStart start) {
        return new ConfirmOutcome(toResponse(new PaymentTransactionService.PaymentConfirmState(
                start.order().getOrderNumber(), OrderStatus.PAYMENT_PROCESSING, PaymentStatus.UNKNOWN,
                start.payment().getAmount(), null)), true);
    }

    private PaymentConfirmResponse toResponse(PaymentTransactionService.PaymentConfirmState state) {
        return new PaymentConfirmResponse(state.orderNumber(), state.orderStatus(), state.paymentStatus(),
                state.amount(), state.paidAt());
    }

    private OrderHeader requireSessionOrder(String orderNumber) {
        OrderHeader order = orderDao.findByOrderNumber(orderNumber);
        if (order == null) throw new BusinessException(PaymentErrorCode.PAYMENT_SESSION_INVALID);
        return order;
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
}
