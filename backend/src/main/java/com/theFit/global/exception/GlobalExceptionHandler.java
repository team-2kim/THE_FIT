package com.theFit.global.exception;

import com.theFit.global.response.ApiResponse;
import com.theFit.domain.memberimage.exception.MemberImageErrorCode;


import lombok.extern.slf4j.Slf4j;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 1. 비즈니스 로직 예외
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(
            BusinessException e
    ) {
        return createErrorResponse(e.getErrorCode());
    }

    // 2. 입력값 검증 실패
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidationException(
            MethodArgumentNotValidException e
    ) {
        return createErrorResponse(
                CommonErrorCode.INVALID_INPUT
        );
    }

    // 3. JSON 파싱 실패
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleJsonParseException(
            HttpMessageNotReadableException e
    ) {
        return createErrorResponse(
                CommonErrorCode.INVALID_INPUT
        );
    }

    // 4. 예상하지 못한 예외
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(
            Exception e
    ) {
        // Spring MVC가 정의한 HTTP 상태 코드 유지
        if (e instanceof ErrorResponse errorResponse) {

            if (errorResponse.getStatusCode().is4xxClientError()) {
                return ResponseEntity
                        .status(errorResponse.getStatusCode())
                        .headers(errorResponse.getHeaders())
                        .body(ApiResponse.error(
                                "HTTP_" + errorResponse.getStatusCode().value(),
                                "요청을 처리할 수 없습니다."
                        ));
            }
        }

        log.error("처리되지 않은 서버 예외: {}",
                e.getClass().getName());

        return createErrorResponse(
                CommonErrorCode.INTERNAL_SERVER_ERROR
        );
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(
            MaxUploadSizeExceededException e
    ) {

        return createErrorResponse(
                MemberImageErrorCode.FILE_TOO_LARGE
        );
    }

    // 공통 오류 응답 생성
    private ResponseEntity<ApiResponse<Void>> createErrorResponse(
            ErrorCode errorCode
    ) {
        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.error(
                        errorCode.getCode(),
                        errorCode.getMessage()
                ));
    }
}