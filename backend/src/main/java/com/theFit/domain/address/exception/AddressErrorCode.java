package com.theFit.domain.address.exception;

import com.theFit.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AddressErrorCode implements ErrorCode {

    ADDRESS_NOT_FOUND(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "배송지를 찾을 수 없습니다."),
    DEFAULT_ADDRESS_REQUIRED(
            HttpStatus.CONFLICT,
            "DEFAULT_ADDRESS_REQUIRED",
            "기본 배송지는 다른 배송지를 기본 배송지로 지정한 뒤 해제할 수 있습니다."
    );

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
