package com.theFit.domain.wishlist.exception;

import com.theFit.global.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum WishlistErrorCode implements ErrorCode {

    PRODUCT_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "PRODUCT_NOT_FOUND",
            "존재하지 않는 상품입니다."
    ),

    PRODUCT_NOT_ON_SALE(
            HttpStatus.CONFLICT,
            "PRODUCT_NOT_ON_SALE",
            "판매 중인 상품만 찜할 수 있습니다."
    );

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}