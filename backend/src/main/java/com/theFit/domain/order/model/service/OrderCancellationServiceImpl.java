package com.theFit.domain.order.model.service;

import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dto.CancellationStatus;
import com.theFit.domain.order.model.dto.OrderCancelRequest;
import com.theFit.domain.order.model.dto.OrderCancellation;
import com.theFit.domain.order.model.dto.OrderCancellationResponse;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.order.model.dto.OrderUtcTime;
import com.theFit.domain.payment.client.TossPaymentClient;
import com.theFit.domain.payment.client.TossProviderException;
import com.theFit.domain.payment.config.TossPaymentProperties;
import com.theFit.domain.payment.model.dto.TossCancelResponse;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import com.theFit.domain.payment.model.service.TossCancellationResponseValidator;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderCancellationServiceImpl implements OrderCancellationService {
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
    private final OrderCancellationTransactionService transactionService;
    private final TossPaymentClient tossPaymentClient;
    private final TossPaymentProperties properties;

    @Override
    public OrderCancellationResponse cancel(Long memberId, String orderNumber, OrderCancelRequest request) {
        if (memberId == null || request == null || request.cancellationRequestId() == null
                || !UUID_PATTERN.matcher(request.cancellationRequestId()).matches()
                || request.cancelReason() == null || request.cancelReason().trim().isEmpty()
                || request.cancelReason().trim().length() > 200) {
            throw new BusinessException(com.theFit.global.exception.CommonErrorCode.INVALID_INPUT);
        }
        String requestId = UUID.fromString(request.cancellationRequestId()).toString().toLowerCase(Locale.ROOT);
        String reason = request.cancelReason().trim();
        OrderCancellationTransactionService.CancellationStart start = transactionService.begin(
                memberId, orderNumber, requestId, reason);
        OrderCancellation cancellation = start.cancellation();
        if (!start.callProvider()) {
            // The unpaid path updates completion timestamps in SQL. Reload so the first response
            // matches a later idempotent replay instead of returning stale null timestamp fields.
            OrderCancellation latest = transactionService.findLatest(memberId, orderNumber);
            return response(latest, start.orderStatus());
        }

        try {
            tossPaymentClient.validateConfigured();
        } catch (BusinessException exception) {
            transactionService.markFailed(cancellation.getOrderCancellationId(), "PAYMENT_NOT_CONFIGURED",
                    "결제 취소 설정을 확인할 수 없습니다.");
            throw exception;
        }
        try {
            TossPaymentResponse result = tossPaymentClient.cancel(cancellation.getPaymentKey(), reason,
                    cancellation.getPgIdempotencyKey());
            finishFromProvider(cancellation, result, "cancel-response");
        } catch (TossProviderException exception) {
            if ("ALREADY_CANCELED".equals(exception.getProviderCode())) {
                resolveAlreadyCanceled(cancellation, exception);
            } else if (exception.isDefinitiveRejection()) {
                transactionService.markFailed(cancellation.getOrderCancellationId(),
                        safeCode(exception.getProviderCode()), "결제 취소가 승인되지 않았습니다.");
                log.warn("Toss cancellation definitively rejected: internalOrderId={} paymentId={} cancellationId={} " +
                                "stage={} httpStatus={} tossCode={} exceptionClass={} reconciliationAttempt={} unknownReason=none",
                        cancellation.getOrderId(), cancellation.getPaymentId(), cancellation.getOrderCancellationId(),
                        exception.getOperation(), exception.getStatusCode(), safeCode(exception.getProviderCode()),
                        exception.getExceptionClass(), cancellation.getReconciliationAttempts());
            } else {
                markUnknown(cancellation, exception.getOperation(), exception.getStatusCode(),
                        exception.getProviderCode(), exception.getExceptionClass(), "provider_cancel_ambiguous");
            }
        } catch (RuntimeException exception) {
            markUnknown(cancellation, "cancel", 0, null, exception.getClass().getSimpleName(),
                    "unexpected_cancel_exception");
        }

        OrderCancellation latest = transactionService.findLatest(memberId, orderNumber);
        OrderStatus status = latest.getCancellationStatus() == CancellationStatus.COMPLETED
                ? OrderStatus.CANCELED : latest.getCancellationStatus() == CancellationStatus.FAILED
                ? latest.getPreviousOrderStatus() : OrderStatus.CANCEL_PENDING;
        return response(latest, status);
    }

    @Override
    public OrderCancellationResponse getCancellation(Long memberId, String orderNumber) {
        OrderCancellation cancellation = transactionService.findLatest(memberId, orderNumber);
        if (cancellation == null) throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_FOUND);
        OrderStatus status = cancellation.getCancellationStatus() == CancellationStatus.COMPLETED
                ? OrderStatus.CANCELED : cancellation.getCancellationStatus() == CancellationStatus.FAILED
                ? cancellation.getPreviousOrderStatus() : OrderStatus.CANCEL_PENDING;
        return response(cancellation, status);
    }

    private void finishFromProvider(OrderCancellation cancellation, TossPaymentResponse result, String stage) {
        String mismatch = TossCancellationResponseValidator.mismatch(cancellation, result,
                properties.expectedApiVersion());
        if (mismatch != null) {
            markUnknown(cancellation, stage, 200, null, null, mismatch);
            return;
        }
        TossCancelResponse cancel = result.cancels().stream()
                .filter(item -> "DONE".equals(item.cancelStatus()))
                .filter(item -> cancellation.getCancelAmount().equals(item.cancelAmount()))
                .reduce((first, second) -> second).orElseThrow();
        transactionService.completePaid(cancellation.getOrderCancellationId(), result, cancel.transactionKey(),
                LocalDateTime.ofInstant(cancel.canceledAt().toInstant(), ZoneOffset.UTC));
        log.info("Toss cancellation completed: internalOrderId={} paymentId={} cancellationId={} stage={} " +
                        "httpStatus=200 tossCode=none exceptionClass=none reconciliationAttempt={} unknownReason=none",
                cancellation.getOrderId(), cancellation.getPaymentId(), cancellation.getOrderCancellationId(), stage,
                cancellation.getReconciliationAttempts());
    }

    private void resolveAlreadyCanceled(OrderCancellation cancellation, TossProviderException original) {
        try {
            TossPaymentResponse observed = tossPaymentClient.findByPaymentKey(cancellation.getPaymentKey());
            finishFromProvider(cancellation, observed, "already-canceled-lookup");
        } catch (RuntimeException lookupFailure) {
            markUnknown(cancellation, "already-canceled-lookup", original.getStatusCode(),
                    original.getProviderCode(), lookupFailure.getClass().getSimpleName(),
                    "already_canceled_lookup_unresolved");
        }
    }

    private void markUnknown(OrderCancellation cancellation, String stage, int status, String providerCode,
                             String exceptionClass, String reason) {
        log.warn("Toss cancellation result unresolved: internalOrderId={} paymentId={} cancellationId={} stage={} " +
                        "httpStatus={} tossCode={} exceptionClass={} reconciliationAttempt={} unknownReason={}",
                cancellation.getOrderId(), cancellation.getPaymentId(), cancellation.getOrderCancellationId(), stage,
                status, safeCode(providerCode), exceptionClass == null ? "none" : exceptionClass,
                (cancellation.getReconciliationAttempts() == null ? 0 : cancellation.getReconciliationAttempts()) + 1,
                reason);
        transactionService.markUnknown(cancellation.getOrderCancellationId(), providerCode,
                "결제 취소 결과를 확인하고 있습니다.");
    }

    private OrderCancellationResponse response(OrderCancellation cancellation, OrderStatus orderStatus) {
        String message = switch (cancellation.getCancellationStatus()) {
            case COMPLETED -> "주문이 취소되었습니다.";
            case PROCESSING, UNKNOWN -> "취소 결과를 확인하고 있습니다.";
            case FAILED -> "결제 취소가 완료되지 않았습니다. 주문 상태를 확인해 주세요.";
        };
        return new OrderCancellationResponse(cancellation.getOrderNumber(), orderStatus,
                cancellation.getCancellationStatus(), cancellation.getCancelAmount(),
                cancellation.getCancellationReason(), OrderUtcTime.fromDatabaseUtc(cancellation.getRequestedAt()),
                OrderUtcTime.fromDatabaseUtc(cancellation.getCompletedAt()), message);
    }

    private String safeCode(String value) {
        return value != null && value.matches("[A-Z0-9_]{1,100}") ? value : "none";
    }
}
