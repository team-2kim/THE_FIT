package com.theFit.domain.order.exception;

import com.theFit.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum OrderErrorCode implements ErrorCode {

    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "주문을 찾을 수 없습니다."),
    DELIVERY_NOT_FOUND(HttpStatus.NOT_FOUND, "DELIVERY_NOT_FOUND", "배송 정보가 아직 등록되지 않았습니다."),
    ORDER_CART_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_CART_ITEM_NOT_FOUND", "주문할 장바구니 항목을 찾을 수 없습니다."),
    ORDER_ADDRESS_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_ADDRESS_NOT_FOUND", "배송지를 찾을 수 없습니다."),
    ORDER_REQUEST_CONFLICT(HttpStatus.CONFLICT, "ORDER_REQUEST_CONFLICT", "같은 주문 요청 식별자가 다른 요청 내용으로 사용되었습니다."),
    ORDER_TOTAL_CHANGED(HttpStatus.CONFLICT, "ORDER_TOTAL_CHANGED", "상품 가격이 변경되었습니다. 주문 금액을 다시 확인해주세요."),
    ORDER_AMOUNT_OVERFLOW(HttpStatus.CONFLICT, "ORDER_AMOUNT_OVERFLOW", "주문 금액이 처리 가능한 범위를 초과했습니다."),
    ORDER_STATE_CONFLICT(HttpStatus.CONFLICT, "ORDER_STATE_CONFLICT", "현재 주문 상태에서는 요청을 처리할 수 없습니다."),
    ORDER_INVENTORY_RESTORE_OVERFLOW(HttpStatus.CONFLICT, "ORDER_INVENTORY_RESTORE_OVERFLOW", "재고 복구 결과가 저장 가능한 범위를 초과했습니다."),
    ORDER_CANCELLATION_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_CANCELLATION_NOT_FOUND", "주문 취소 정보를 찾을 수 없습니다."),
    ORDER_CANCELLATION_NOT_ALLOWED(HttpStatus.CONFLICT, "ORDER_CANCELLATION_NOT_ALLOWED", "현재 주문 상태에서는 취소할 수 없습니다."),
    ORDER_CANCELLATION_REQUEST_CONFLICT(HttpStatus.CONFLICT, "ORDER_CANCELLATION_REQUEST_CONFLICT", "같은 취소 요청 식별자가 다른 취소 사유로 사용되었습니다."),
    ORDER_CANCELLATION_AMOUNT_MISMATCH(HttpStatus.CONFLICT, "ORDER_CANCELLATION_AMOUNT_MISMATCH", "승인된 결제 금액과 주문 금액이 일치하지 않습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
