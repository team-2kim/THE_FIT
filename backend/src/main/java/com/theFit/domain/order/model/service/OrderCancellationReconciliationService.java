package com.theFit.domain.order.model.service;

import com.theFit.domain.order.model.dto.CancellationStatus;
import com.theFit.domain.order.model.dto.OrderCancellation;
import com.theFit.domain.payment.client.TossPaymentClient;
import com.theFit.domain.payment.client.TossProviderException;
import com.theFit.domain.payment.config.TossPaymentProperties;
import com.theFit.domain.payment.model.dto.TossCancelResponse;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import com.theFit.domain.payment.model.service.TossCancellationResponseValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderCancellationReconciliationService {
    private static final long TOSS_IDEMPOTENCY_DAYS = 15;
    private final OrderCancellationTransactionService transactionService;
    private final TossPaymentClient tossPaymentClient;
    private final TossPaymentProperties properties;

    public void reconcileBatch() {
        if (properties.tossSecretKey() == null || !properties.tossSecretKey().startsWith("test_sk_")) {
            log.warn("Order cancellation reconciliation skipped: stage=configuration reason=test_secret_unavailable_or_invalid");
            return;
        }
        transactionService.findReconciliationCandidates(properties.reconciliationStaleAfter().toSeconds(),
                        properties.reconciliationBatchSize(), properties.maxReconciliationAttempts())
                .forEach(this::reconcileSafely);
        transactionService.findManualReviewIds(properties.reconciliationStaleAfter().toSeconds(),
                        properties.reconciliationBatchSize(), properties.maxReconciliationAttempts())
                .forEach(this::reviewSafely);
    }

    public void reconcileSafely(Long cancellationId) {
        if (!transactionService.claimForReconciliation(cancellationId,
                properties.reconciliationStaleAfter().toSeconds(), properties.maxReconciliationAttempts())) return;
        OrderCancellation cancellation = transactionService.findForReconciliation(cancellationId);
        if (!isUnresolved(cancellation)) return;
        try {
            TossPaymentResponse observed = tossPaymentClient.findByPaymentKey(cancellation.getPaymentKey());
            if (isCanceled(cancellation, observed)) {
                complete(cancellation, observed, "provider-cancel-lookup");
                return;
            }
            if (observed == null || !"DONE".equals(observed.status())
                    || !cancellation.getPaymentAmount().equals(observed.totalAmount())
                    || !cancellation.getPgOrderId().equals(observed.orderId())
                    || !cancellation.getPaymentKey().equals(observed.paymentKey())
                    || !Integer.valueOf(cancellation.getPaymentAmount()).equals(observed.balanceAmount())) {
                markUnknown(cancellation, "provider-cancel-lookup", 200, null, null,
                        "provider_cancel_state_not_final");
                return;
            }

            if (idempotencyStillValid(cancellation)) {
                // Same body, saved reason and original Idempotency-Key. Toss documents a 15 day window.
                TossPaymentResponse retried = tossPaymentClient.cancel(cancellation.getPaymentKey(),
                        cancellation.getCancellationReason(), cancellation.getPgIdempotencyKey());
                if (isCanceled(cancellation, retried)) {
                    complete(cancellation, retried, "same-key-cancel-retry");
                } else {
                    markUnknown(cancellation, "same-key-cancel-retry", 200, null, null,
                            "provider_retry_response_unconfirmed");
                }
            } else {
                markUnknown(cancellation, "provider-cancel-lookup", 200, null, null,
                        "idempotency_window_elapsed_manual_review");
            }
        } catch (TossProviderException exception) {
            if (exception.isDefinitiveRejection()) {
                transactionService.markFailed(cancellationId, safeCode(exception.getProviderCode()),
                        "결제 취소가 완료되지 않았습니다.");
                log.warn("Order cancellation definitively rejected during reconciliation: internalOrderId={} paymentId={} " +
                                "cancellationId={} stage={} httpStatus={} tossCode={} exceptionClass={} reconciliationAttempt={} unknownReason=none",
                        cancellation.getOrderId(), cancellation.getPaymentId(), cancellationId,
                        exception.getOperation(), exception.getStatusCode(), safeCode(exception.getProviderCode()),
                        exception.getExceptionClass(), cancellation.getReconciliationAttempts());
            } else {
                markUnknown(cancellation, exception.getOperation(), exception.getStatusCode(),
                        exception.getProviderCode(), exception.getExceptionClass(), "provider_reconciliation_ambiguous");
            }
        } catch (RuntimeException exception) {
            markUnknown(cancellation, "cancellation-reconciliation", 0, null,
                    exception.getClass().getSimpleName(), "unexpected_reconciliation_exception");
        }
    }

    private void reviewSafely(Long cancellationId) {
        OrderCancellation cancellation = transactionService.findForReconciliation(cancellationId);
        if (!isUnresolved(cancellation)) return;
        try {
            TossPaymentResponse observed = tossPaymentClient.findByPaymentKey(cancellation.getPaymentKey());
            if (isCanceled(cancellation, observed)) complete(cancellation, observed, "manual-review-lookup");
            else log.warn("Order cancellation needs manual review: internalOrderId={} paymentId={} cancellationId={} " +
                            "stage=manual-review-lookup httpStatus=200 tossCode=none exceptionClass=none " +
                            "reconciliationAttempt={} unknownReason=provider_cancellation_not_confirmed",
                    cancellation.getOrderId(), cancellation.getPaymentId(), cancellationId,
                    cancellation.getReconciliationAttempts());
        } catch (RuntimeException exception) {
            log.warn("Order cancellation manual review lookup failed: internalOrderId={} paymentId={} cancellationId={} " +
                            "stage=manual-review-lookup httpStatus={} tossCode=none exceptionClass={} reconciliationAttempt={} " +
                            "unknownReason=provider_lookup_ambiguous",
                    cancellation.getOrderId(), cancellation.getPaymentId(), cancellationId,
                    exception instanceof TossProviderException provider ? provider.getStatusCode() : 0,
                    exception.getClass().getSimpleName(), cancellation.getReconciliationAttempts());
        } finally {
            transactionService.touchManualReview(cancellationId);
        }
    }

    private boolean isCanceled(OrderCancellation cancellation, TossPaymentResponse response) {
        return "CANCELED".equals(response == null ? null : response.status())
                && TossCancellationResponseValidator.mismatch(cancellation, response, properties.expectedApiVersion()) == null;
    }

    private void complete(OrderCancellation cancellation, TossPaymentResponse response, String stage) {
        TossCancelResponse matching = response.cancels().stream()
                .filter(item -> "DONE".equals(item.cancelStatus()))
                .filter(item -> cancellation.getCancelAmount().equals(item.cancelAmount()))
                .reduce((first, second) -> second).orElseThrow();
        transactionService.completePaid(cancellation.getOrderCancellationId(), response,
                matching.transactionKey(), LocalDateTime.ofInstant(matching.canceledAt().toInstant(), ZoneOffset.UTC));
        log.info("Order cancellation confirmed: internalOrderId={} paymentId={} cancellationId={} stage={} httpStatus=200 " +
                        "tossCode=none exceptionClass=none reconciliationAttempt={} unknownReason=none",
                cancellation.getOrderId(), cancellation.getPaymentId(), cancellation.getOrderCancellationId(), stage,
                cancellation.getReconciliationAttempts());
    }

    private void markUnknown(OrderCancellation cancellation, String stage, int status, String code,
                             String exceptionClass, String reason) {
        transactionService.markUnknown(cancellation.getOrderCancellationId(), code,
                "결제 취소 결과를 확인하고 있습니다.");
        log.warn("Order cancellation unresolved: internalOrderId={} paymentId={} cancellationId={} stage={} httpStatus={} " +
                        "tossCode={} exceptionClass={} reconciliationAttempt={} unknownReason={}",
                cancellation.getOrderId(), cancellation.getPaymentId(), cancellation.getOrderCancellationId(), stage,
                status, safeCode(code), exceptionClass == null ? "none" : exceptionClass,
                cancellation.getReconciliationAttempts() + 1, reason);
    }

    private boolean idempotencyStillValid(OrderCancellation cancellation) {
        LocalDateTime requested = cancellation.getRequestedAt();
        return requested != null && requested.toInstant(ZoneOffset.UTC)
                .plusSeconds(TOSS_IDEMPOTENCY_DAYS * 24 * 60 * 60).isAfter(Instant.now());
    }

    private boolean isUnresolved(OrderCancellation cancellation) {
        return cancellation != null && (cancellation.getCancellationStatus() == CancellationStatus.PROCESSING
                || cancellation.getCancellationStatus() == CancellationStatus.UNKNOWN);
    }

    private String safeCode(String code) {
        return code != null && code.matches("[A-Z0-9_]{1,100}") ? code : "CANCELLATION_UNRESOLVED";
    }
}
