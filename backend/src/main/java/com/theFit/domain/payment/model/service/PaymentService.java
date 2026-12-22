package com.theFit.domain.payment.model.service;

import com.theFit.domain.payment.model.dto.PaymentConfirmRequest;
import com.theFit.domain.payment.model.dto.PaymentMobileResponse;
import com.theFit.domain.payment.model.dto.PaymentMobileStatusResponse;
import com.theFit.domain.payment.model.dto.PaymentPrepareRequest;
import com.theFit.domain.payment.model.dto.PaymentPrepareResponse;
import com.theFit.domain.payment.model.dto.PaymentQrResponse;

public interface PaymentService {
    PaymentQrResponse issueQr(Long memberId, String orderNumber);
    PaymentSessionService.IssuedMobileSession exchangeQr(String token);
    PaymentMobileResponse getMobileDetails(String sessionId);
    PaymentMobileStatusResponse getMobileStatus(String sessionId);
    PaymentPrepareResponse prepare(Long memberId, String sessionId, PaymentPrepareRequest request);
    ConfirmOutcome confirm(Long memberId, String sessionId, PaymentConfirmRequest request);

    record ConfirmOutcome(com.theFit.domain.payment.model.dto.PaymentConfirmResponse response, boolean pending) {
    }
}
