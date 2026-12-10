package com.theFit.domain.bodyprofile.exception;

import com.theFit.global.exception.ErrorCode;

import org.springframework.http.HttpStatus;

public enum BodyProfileErrorCode implements ErrorCode {

    AI_SERVER_ERROR(
            HttpStatus.BAD_GATEWAY,
            "체형 분석 서버 요청에 실패했습니다."
    ),

    AI_INVALID_RESPONSE(
            HttpStatus.BAD_GATEWAY,
            "체형 분석 서버의 응답이 올바르지 않습니다."
    ),

    AI_SERVER_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "체형 분석 서버에 연결할 수 없습니다."
    );

    private final HttpStatus httpStatus;
    private final String message;

    BodyProfileErrorCode(
            HttpStatus httpStatus,
            String message
    ) {
        this.httpStatus = httpStatus;
        this.message = message;
    }

    @Override
    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    @Override
    public String getCode() {
        return name();
    }

    @Override
    public String getMessage() {
        return message;
    }
}