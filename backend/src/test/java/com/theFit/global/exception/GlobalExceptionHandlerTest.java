package com.theFit.global.exception;

import com.theFit.global.response.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.core.MethodParameter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.mockito.Mockito.mock;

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

    @Test
    @DisplayName("입력값 검증 실패 시 HTTP 400 응답 반환")
    void handleValidationException() {

        GlobalExceptionHandler handler =
                new GlobalExceptionHandler();

        MethodArgumentNotValidException exception =
                new MethodArgumentNotValidException(
                        mock(MethodParameter.class),
                        new BeanPropertyBindingResult(
                                new Object(), "request"
                        )
                );

        ResponseEntity<ApiResponse<Void>> response =
                handler.handleValidationException(exception);

        assertEquals(400, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals(
                "INVALID_INPUT",
                response.getBody().error().code()
        );
    }

    @Test
    @DisplayName("JSON 파싱 실패 시 HTTP 400 응답 반환")
    void handleJsonParseException() {

        GlobalExceptionHandler handler =
                new GlobalExceptionHandler();

        HttpMessageNotReadableException exception =
                mock(HttpMessageNotReadableException.class);

        ResponseEntity<ApiResponse<Void>> response =
                handler.handleJsonParseException(exception);

        assertEquals(400, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals(
                "INVALID_INPUT",
                response.getBody().error().code()
        );
    }

    @Test
    @DisplayName("예상하지 못한 예외 발생 시 HTTP 500 응답 반환")
    void handleUnexpectedException() {

        GlobalExceptionHandler handler =
                new GlobalExceptionHandler();

        ResponseEntity<ApiResponse<Void>> response =
                handler.handleUnexpectedException(
                        new RuntimeException("테스트 서버 오류")
                );

        assertEquals(500, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals(
                "INTERNAL_SERVER_ERROR",
                response.getBody().error().code()
        );
        assertEquals(
                "서버 내부 오류가 발생했습니다.",
                response.getBody().error().message()
        );
    }
}