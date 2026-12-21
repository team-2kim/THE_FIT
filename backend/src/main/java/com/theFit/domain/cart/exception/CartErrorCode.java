package com.theFit.domain.cart.exception;

import com.theFit.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum CartErrorCode implements ErrorCode {

    CART_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "장바구니 항목을 찾을 수 없습니다."),
    PRODUCT_OPTION_NOT_FOUND(HttpStatus.NOT_FOUND, "PRODUCT_OPTION_NOT_FOUND", "상품 옵션을 찾을 수 없습니다."),
    PRODUCT_NOT_ON_SALE(HttpStatus.CONFLICT, "PRODUCT_NOT_ON_SALE", "판매 중인 상품만 장바구니에 담을 수 있습니다."),
    PRODUCT_OPTION_INACTIVE(HttpStatus.CONFLICT, "PRODUCT_OPTION_INACTIVE", "판매가 비활성화된 상품 옵션입니다."),
    PRODUCT_OUT_OF_STOCK(HttpStatus.CONFLICT, "PRODUCT_OUT_OF_STOCK", "품절된 상품 옵션입니다."),
    INSUFFICIENT_STOCK(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", "요청한 수량이 현재 옵션 재고보다 많습니다."),
    CART_TOTAL_OVERFLOW(HttpStatus.CONFLICT, "CART_TOTAL_OVERFLOW", "장바구니 합계가 처리 가능한 범위를 초과했습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
