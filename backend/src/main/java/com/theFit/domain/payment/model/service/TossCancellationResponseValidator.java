package com.theFit.domain.payment.model.service;

import com.theFit.domain.order.model.dto.OrderCancellation;
import com.theFit.domain.payment.model.dto.TossCancelResponse;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;

/** Checks only provider values required to prove a full, successful cancellation. */
public final class TossCancellationResponseValidator {
    private TossCancellationResponseValidator() {
    }

    public static String mismatch(OrderCancellation cancellation, TossPaymentResponse response,
                                  String expectedApiVersion) {
        if (response == null) return "provider_cancel_response_missing";
        if (!expectedApiVersion.equals(response.version())) return "provider_api_version_mismatch";
        if (!"CANCELED".equals(response.status())) return "provider_status_not_canceled";
        if (!safeEquals(cancellation.getPaymentKey(), response.paymentKey())) return "payment_key_mismatch";
        if (!safeEquals(cancellation.getPgOrderId(), response.orderId())) return "pg_order_id_mismatch";
        if (!cancellation.getCancelAmount().equals(response.totalAmount())) return "payment_amount_mismatch";
        if (!"KRW".equals(response.currency())) return "payment_currency_mismatch";
        if (!Integer.valueOf(0).equals(response.balanceAmount())) return "cancel_balance_not_zero";
        if (response.cancels() == null || response.cancels().isEmpty()) return "cancel_history_missing";
        TossCancelResponse matching = response.cancels().stream()
                .filter(cancel -> "DONE".equals(cancel.cancelStatus()))
                .filter(cancel -> cancellation.getCancelAmount().equals(cancel.cancelAmount()))
                .reduce((first, second) -> second).orElse(null);
        if (matching == null) return "full_cancel_record_missing";
        if (matching.transactionKey() == null || matching.transactionKey().isBlank()) return "cancel_transaction_key_missing";
        if (matching.canceledAt() == null) return "cancel_timestamp_missing";
        return null;
    }

    private static boolean safeEquals(String left, String right) {
        return left != null && left.equals(right);
    }
}
