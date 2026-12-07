package com.theFit.global.exception;

import com.theFit.global.response.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    @Test
    @DisplayName("공통 오류 코드 정보 확인")
    void commonErrorCode() {
        ErrorCode errorCode = CommonErrorCode.NOT_FOUND;

        assertEquals(HttpStatus.NOT_FOUND, errorCode.getHttpStatus());
        assertEquals("NOT_FOUND", errorCode.getCode());
        assertEquals("존재하지 않는 데이터입니다.",
                errorCode.getMessage());
    }

    @Test
    @DisplayName("비즈니스 예외 발생 및 오류 정보 확인")
    void businessException() {
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> {
                    throw new BusinessException(
                            CommonErrorCode.NOT_FOUND
                    );
                }
        );

        assertEquals(CommonErrorCode.NOT_FOUND,
                exception.getErrorCode());
        assertEquals("존재하지 않는 데이터입니다.",
                exception.getMessage());
    }

    @Test
    @DisplayName("비즈니스 예외의 HTTP 오류 응답 변환")
    void handleBusinessException() {
        GlobalExceptionHandler handler =
                new GlobalExceptionHandler();

        BusinessException exception =
                new BusinessException(CommonErrorCode.NOT_FOUND);

        ResponseEntity<ApiResponse<Void>> response =
                handler.handleBusinessException(exception);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());

        ApiResponse<Void> body = response.getBody();

        assertNotNull(body);
        assertFalse(body.success());
        assertNull(body.data());
        assertNotNull(body.error());
        assertEquals("NOT_FOUND", body.error().code());
        assertEquals("존재하지 않는 데이터입니다.",
                body.error().message());
    }
}