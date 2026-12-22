package com.theFit.domain.payment.model.service;

import com.theFit.domain.payment.model.dto.PaymentRecord;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;

/** Validates only fields that are meaningful for a provider response status. */
final class TossPaymentResponseValidator {
    private TossPaymentResponseValidator() {
    }

    static String doneMismatch(PaymentRecord payment, TossPaymentResponse response, String expectedVersion) {
        if (!"DONE".equals(response.status())) return "provider_status_not_done";
        if (!expectedVersion.equals(response.version())) return "provider_api_version_mismatch";
        if (payment.getPaymentKey() == null || !payment.getPaymentKey().equals(response.paymentKey())) {
            return "payment_key_mismatch";
        }
        if (!payment.getPgOrderId().equals(response.orderId())) return "pg_order_id_mismatch";
        if (!payment.getAmount().equals(response.totalAmount())) return "payment_amount_mismatch";
        if (!"KRW".equals(response.currency())) return "payment_currency_mismatch";
        if (!"카드".equals(response.method()) && !"간편결제".equals(response.method())) {
            return "unsupported_payment_method";
        }
        return null;
    }

    static String terminalFailureMismatch(PaymentRecord payment, TossPaymentResponse response,
                                          String expectedVersion) {
        if (!"ABORTED".equals(response.status()) && !"EXPIRED".equals(response.status())) {
            return "provider_status_not_terminal_failure";
        }
        if (!expectedVersion.equals(response.version())) return "provider_api_version_mismatch";
        if (!payment.getPgOrderId().equals(response.orderId())) return "pg_order_id_mismatch";
        if (!payment.getAmount().equals(response.totalAmount())) return "payment_amount_mismatch";
        if (!"KRW".equals(response.currency())) return "payment_currency_mismatch";
        // Toss may omit these fields for an unapproved/expired payment. If a key is returned,
        // it still must agree with the attempted key persisted by THE FIT.
        if (payment.getPaymentKey() != null && response.paymentKey() != null
                && !payment.getPaymentKey().equals(response.paymentKey())) return "payment_key_mismatch";
        return null;
    }
}
