package com.theFit.domain.payment.exception;

import com.theFit.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PaymentErrorCode implements ErrorCode {
    PAYMENT_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_NOT_CONFIGURED", "결제 설정이 완료되지 않았습니다."),
    PAYMENT_TEST_KEY_REQUIRED(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_TEST_KEY_REQUIRED", "테스트 결제 키만 사용할 수 있습니다."),
    PAYMENT_ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "결제할 주문을 찾을 수 없습니다."),
    PAYMENT_ORDER_STATE_CONFLICT(HttpStatus.CONFLICT, "PAYMENT_ORDER_STATE_CONFLICT", "현재 주문 상태에서는 결제를 진행할 수 없습니다."),
    PAYMENT_ORDER_EXPIRED(HttpStatus.CONFLICT, "PAYMENT_ORDER_EXPIRED", "결제 가능 시간이 만료되었습니다."),
    PAYMENT_AMOUNT_MISMATCH(HttpStatus.CONFLICT, "PAYMENT_AMOUNT_MISMATCH", "결제 금액이 주문 금액과 일치하지 않습니다."),
    PAYMENT_REQUEST_MISMATCH(HttpStatus.CONFLICT, "PAYMENT_REQUEST_MISMATCH", "결제 요청 정보가 일치하지 않습니다."),
    PAYMENT_ALREADY_PROCESSING(HttpStatus.CONFLICT, "PAYMENT_ALREADY_PROCESSING", "결제 결과를 확인하고 있습니다."),
    PAYMENT_QR_INVALID(HttpStatus.BAD_REQUEST, "PAYMENT_QR_INVALID", "QR 결제 링크가 유효하지 않거나 이미 사용되었습니다."),
    PAYMENT_QR_EXPIRED(HttpStatus.GONE, "PAYMENT_QR_EXPIRED", "QR 결제 링크가 만료되었습니다."),
    PAYMENT_QR_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "PAYMENT_QR_RATE_LIMITED", "잠시 후 QR 결제 링크를 다시 발급해 주세요."),
    PAYMENT_SESSION_INVALID(HttpStatus.UNAUTHORIZED, "PAYMENT_SESSION_INVALID", "모바일 결제 세션이 유효하지 않거나 만료되었습니다."),
    PAYMENT_ORIGIN_REJECTED(HttpStatus.FORBIDDEN, "PAYMENT_ORIGIN_REJECTED", "허용되지 않은 결제 요청입니다."),
    PAYMENT_SESSION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_SESSION_UNAVAILABLE", "결제 세션을 확인할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    PAYMENT_FAILED(HttpStatus.CONFLICT, "PAYMENT_FAILED", "결제가 승인되지 않았습니다."),
    PAYMENT_RESULT_UNKNOWN(HttpStatus.ACCEPTED, "PAYMENT_RESULT_UNKNOWN", "결제 결과를 확인하고 있습니다. 화면을 닫지 말고 잠시 후 상태를 다시 확인해 주세요."),
    PAYMENT_PROVIDER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_PROVIDER_UNAVAILABLE", "결제 서비스 응답을 확인할 수 없습니다."),
    PAYMENT_RESTORE_OVERFLOW(HttpStatus.CONFLICT, "PAYMENT_RESTORE_OVERFLOW", "결제 실패 후 재고 복구를 완료할 수 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
