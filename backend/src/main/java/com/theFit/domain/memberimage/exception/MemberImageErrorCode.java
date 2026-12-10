package com.theFit.domain.memberimage.exception;

import com.theFit.global.exception.ErrorCode;

import org.springframework.http.HttpStatus;

public enum MemberImageErrorCode implements ErrorCode {

    EMPTY_FILE(
            HttpStatus.BAD_REQUEST,
            "업로드할 이미지 파일이 없습니다."
    ),

    INVALID_IMAGE_TYPE(
            HttpStatus.BAD_REQUEST,
            "JPG, PNG, WEBP 형식의 이미지만 업로드할 수 있습니다."
    ),

    INVALID_IMAGE(
            HttpStatus.BAD_REQUEST,
            "올바르지 않은 이미지 파일입니다."
    ),

    FILE_TOO_LARGE(
            HttpStatus.PAYLOAD_TOO_LARGE,
            "이미지 파일은 10MB 이하여야 합니다."
    ),

    IMAGE_STORAGE_ERROR(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "이미지 파일 처리 중 오류가 발생했습니다."
    );

    private final HttpStatus httpStatus;
    private final String message;

    MemberImageErrorCode(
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