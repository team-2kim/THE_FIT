package com.theFit.domain.payment.model.service;

import com.theFit.domain.payment.client.TossPaymentClient;
import com.theFit.domain.payment.client.TossProviderException;
import com.theFit.domain.payment.config.TossPaymentProperties;
import com.theFit.domain.payment.model.dao.PaymentDao;
import com.theFit.domain.payment.model.dto.PaymentRecord;
import com.theFit.domain.payment.model.dto.PaymentStatus;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentReconciliationService {
    private final PaymentDao paymentDao;
    private final PaymentTransactionService transactionService;
    private final TossPaymentClient tossPaymentClient;
    private final TossPaymentProperties properties;

    public void reconcileBatch() {
        if (properties.tossSecretKey() == null || properties.tossSecretKey().isBlank()
                || !properties.tossSecretKey().startsWith("test_sk_")) {
            log.warn("Payment reconciliation skipped: stage=configuration reason=test_secret_unavailable_or_invalid");
            return;
        }
        List<Long> ids = paymentDao.findReconciliationCandidates(
                properties.reconciliationStaleAfter().toSeconds(), properties.reconciliationBatchSize(),
                properties.maxReconciliationAttempts());
        ids.forEach(this::reconcileSafely);

        List<Long> reviewIds = paymentDao.findManualReviewIds(properties.reconciliationBatchSize(),
                properties.maxReconciliationAttempts(), properties.reconciliationStaleAfter().toSeconds());
        reviewIds.forEach(this::recheckManualReviewSafely);
    }

    public void reconcileSafely(Long paymentId) {
        PaymentRecord payment = transactionService.findForReconciliation(paymentId);
        if (!isUnresolved(payment)) return;

        TossPaymentResponse observed;
        try {
            observed = findProviderPayment(payment);
        } catch (TossProviderException exception) {
            int nextAttempt = reconciliationAttempt(payment) + 1;
            transactionService.incrementReconciliationAttempts(paymentId);
            logReconciliationIssue(payment, exception.getOperation(), exception.getStatusCode(),
                    exception.getProviderCode(), exception.getExceptionClass(),
                    "provider_lookup_ambiguous", nextAttempt);
            return;
        } catch (RuntimeException exception) {
            int nextAttempt = reconciliationAttempt(payment) + 1;
            transactionService.incrementReconciliationAttempts(paymentId);
            logReconciliationIssue(payment, "provider-lookup", 0, null, exception.getClass().getSimpleName(),
                    "provider_lookup_unexpected_exception", nextAttempt);
            return;
        }

        if (observed != null && "DONE".equals(observed.status())) {
            String mismatch = TossPaymentResponseValidator.doneMismatch(payment, observed,
                    properties.expectedApiVersion());
            if (mismatch == null) {
                transactionService.completeSuccess(paymentId, observed);
                log.info("Payment reconciliation confirmed paid: internalOrderId={} paymentId={} stage=provider-lookup " +
                                "httpStatus=200 tossCode=none exceptionClass=none reconciliationAttempt={} unknownReason=none",
                        payment.getOrderId(), paymentId, reconciliationAttempt(payment));
            } else {
                preserveUnknown(payment, "provider-lookup-validation", mismatch,
                        200, null, null);
            }
            return;
        }
        if (observed != null && isFinalFailure(observed.status())) {
            String mismatch = TossPaymentResponseValidator.terminalFailureMismatch(payment, observed,
                    properties.expectedApiVersion());
            if (mismatch == null) {
                transactionService.completeFailure(paymentId, "TOSS_" + observed.status(),
                        "결제 승인이 완료되지 않았습니다.");
                log.info("Payment reconciliation confirmed failure: internalOrderId={} paymentId={} stage=provider-lookup " +
                                "httpStatus=200 tossCode=none exceptionClass=none reconciliationAttempt={} unknownReason=none",
                        payment.getOrderId(), paymentId, reconciliationAttempt(payment));
            } else {
                preserveUnknown(payment, "provider-lookup-validation", mismatch, 200, null, null);
            }
            return;
        }
        if (observed != null && !"IN_PROGRESS".equals(observed.status())) {
            preserveUnknown(payment, "provider-lookup", "unsupported_provider_status", 200, null, null);
            return;
        }

        String unresolvedReason = observed == null ? "provider_payment_not_found" : "provider_status_in_progress";
        int retryStatus = observed == null ? 404 : 200;
        String retryCode = null;
        String retryExceptionClass = null;
        // A missing approved record is not a failure. Retry only the identical confirmation
        // while its original order window is open, using the persisted Toss idempotency key.
        if (reconciliationAttempt(payment) + 1 >= properties.confirmRetryThreshold()
                && payment.getPaymentKey() != null
                && payment.getPaymentExpiresAt() != null
                && payment.getPaymentExpiresAt().toInstant(ZoneOffset.UTC).isAfter(Instant.now())) {
            try {
                TossPaymentResponse retried = tossPaymentClient.confirm(payment.getPaymentKey(), payment.getPgOrderId(),
                        payment.getAmount(), payment.getPaymentRequestId());
                if (retried != null && "DONE".equals(retried.status())) {
                    String mismatch = TossPaymentResponseValidator.doneMismatch(payment, retried,
                            properties.expectedApiVersion());
                    if (mismatch == null) {
                        transactionService.completeSuccess(paymentId, retried);
                        log.info("Payment reconciliation retry confirmed paid: internalOrderId={} paymentId={} " +
                                        "stage=confirm-retry httpStatus=200 tossCode=none exceptionClass=none " +
                                        "reconciliationAttempt={} unknownReason=none",
                                payment.getOrderId(), paymentId, reconciliationAttempt(payment));
                        return;
                    }
                    unresolvedReason = mismatch;
                } else if (retried != null && isFinalFailure(retried.status())) {
                    String mismatch = TossPaymentResponseValidator.terminalFailureMismatch(payment, retried,
                            properties.expectedApiVersion());
                    if (mismatch == null) {
                        transactionService.completeFailure(paymentId, "TOSS_" + retried.status(),
                                "결제 승인이 완료되지 않았습니다.");
                        return;
                    }
                    unresolvedReason = mismatch;
                } else if (retried == null) {
                    unresolvedReason = "confirm_retry_empty_response";
                } else {
                    unresolvedReason = "confirm_retry_nonterminal_status";
                }
            } catch (TossProviderException exception) {
                if (exception.isDefinitiveRejection()) {
                    logReconciliationIssue(payment, exception.getOperation(), exception.getStatusCode(),
                            exception.getProviderCode(), exception.getExceptionClass(),
                            "definitive_confirm_retry_rejection", reconciliationAttempt(payment) + 1);
                    // A retry authentication or IP policy rejection cannot prove that an earlier
                    // ambiguous request was not approved under the original credentials.
                    if (!isCredentialOrPolicyRejection(exception)) {
                        transactionService.completeFailure(paymentId, "TOSS_REQUEST_REJECTED",
                                "결제 승인 요청이 거절되었습니다.");
                        return;
                    }
                }
                unresolvedReason = isCredentialOrPolicyRejection(exception)
                        ? "retry_credential_or_policy_rejection" : "confirm_retry_ambiguous";
                retryStatus = exception.getStatusCode();
                retryCode = exception.getProviderCode();
                retryExceptionClass = exception.getExceptionClass();
            } catch (RuntimeException exception) {
                unresolvedReason = "confirm_retry_unexpected_exception";
                retryStatus = 0;
                retryExceptionClass = exception.getClass().getSimpleName();
            }
        }
        preserveUnknown(payment, "confirm-retry-or-provider-lookup", unresolvedReason,
                retryStatus, retryCode, retryExceptionClass);
    }

    /**
     * Capped payments are checked through read-only provider queries. This path never resends an
     * approval POST and only finalizes a payment from a validated provider terminal response.
     */
    public void recheckManualReviewSafely(Long paymentId) {
        PaymentRecord payment = transactionService.findForReconciliation(paymentId);
        if (!isUnresolved(payment)) return;

        try {
            TossPaymentResponse observed = findProviderPayment(payment);
            if (observed != null && "DONE".equals(observed.status())) {
                String mismatch = TossPaymentResponseValidator.doneMismatch(payment, observed,
                        properties.expectedApiVersion());
                if (mismatch == null) {
                    transactionService.completeSuccess(paymentId, observed);
                    log.info("Manual payment review confirmed paid: internalOrderId={} paymentId={} stage=provider-lookup " +
                                    "httpStatus=200 tossCode=none exceptionClass=none reconciliationAttempt={} unknownReason=none",
                            payment.getOrderId(), paymentId, reconciliationAttempt(payment));
                    return;
                }
                logReconciliationIssue(payment, "manual-review-validation", 200, null, null,
                        mismatch, reconciliationAttempt(payment));
            } else if (observed != null && isFinalFailure(observed.status())) {
                String mismatch = TossPaymentResponseValidator.terminalFailureMismatch(payment, observed,
                        properties.expectedApiVersion());
                if (mismatch == null) {
                    transactionService.completeFailure(paymentId, "TOSS_" + observed.status(),
                            "결제 승인이 완료되지 않았습니다.");
                    log.info("Manual payment review confirmed failure: internalOrderId={} paymentId={} stage=provider-lookup " +
                                    "httpStatus=200 tossCode=none exceptionClass=none reconciliationAttempt={} unknownReason=none",
                            payment.getOrderId(), paymentId, reconciliationAttempt(payment));
                    return;
                }
                logReconciliationIssue(payment, "manual-review-validation", 200, null, null, mismatch,
                        reconciliationAttempt(payment));
            } else {
                logReconciliationIssue(payment, "manual-review-lookup", observed == null ? 404 : 200, null, null,
                        observed == null ? "provider_payment_not_found" : "provider_status_not_terminal",
                        reconciliationAttempt(payment));
            }
        } catch (TossProviderException exception) {
            logReconciliationIssue(payment, exception.getOperation(), exception.getStatusCode(),
                    exception.getProviderCode(), exception.getExceptionClass(),
                    "manual_review_provider_lookup_ambiguous", reconciliationAttempt(payment));
        } catch (RuntimeException exception) {
            logReconciliationIssue(payment, "manual-review-lookup", 0, null,
                    exception.getClass().getSimpleName(), "manual_review_unexpected_exception",
                    reconciliationAttempt(payment));
        } finally {
            transactionService.touchManualReview(paymentId);
        }
    }

    private TossPaymentResponse findProviderPayment(PaymentRecord payment) {
        try {
            return tossPaymentClient.findByOrderId(payment.getPgOrderId());
        } catch (TossProviderException orderLookup) {
            if (!orderLookup.isNotFound()) throw orderLookup;
            if (payment.getPaymentKey() == null) return null;
            try {
                return tossPaymentClient.findByPaymentKey(payment.getPaymentKey());
            } catch (TossProviderException paymentLookup) {
                if (!paymentLookup.isNotFound()) throw paymentLookup;
                return null;
            }
        }
    }

    private void preserveUnknown(PaymentRecord payment, String stage, String reason, int httpStatus,
                                 String tossCode, String exceptionClass) {
        int nextAttempt = reconciliationAttempt(payment) + 1;
        logReconciliationIssue(payment, stage, httpStatus, tossCode, exceptionClass, reason, nextAttempt);
        transactionService.markUnknown(payment.getPaymentId());
    }

    private void logReconciliationIssue(PaymentRecord payment, String step, int httpStatus, String tossCode,
                                        String exceptionClass, String reason, int attempt) {
        log.warn("Payment reconciliation unresolved: internalOrderId={} paymentId={} stage={} httpStatus={} tossCode={} " +
                        "exceptionClass={} reconciliationAttempt={} unknownReason={}",
                payment.getOrderId(), payment.getPaymentId(), step, httpStatus, tossCode,
                exceptionClass, attempt, reason);
    }

    private boolean isUnresolved(PaymentRecord payment) {
        return payment != null && (payment.getPaymentStatus() == PaymentStatus.PROCESSING
                || payment.getPaymentStatus() == PaymentStatus.UNKNOWN);
    }

    private int reconciliationAttempt(PaymentRecord payment) {
        return payment.getReconciliationAttempts() == null ? 0 : payment.getReconciliationAttempts();
    }

    private boolean isFinalFailure(String status) {
        return "ABORTED".equals(status) || "EXPIRED".equals(status);
    }

    private boolean isCredentialOrPolicyRejection(TossProviderException exception) {
        return exception.getStatusCode() == 401
                || (exception.getStatusCode() == 403
                && ("API_KEY_ACCESS_DENIED".equals(exception.getProviderCode())
                || "INCORRECT_BASIC_AUTH_FORMAT".equals(exception.getProviderCode())));
    }
}
