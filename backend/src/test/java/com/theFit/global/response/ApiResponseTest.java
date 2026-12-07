package com.theFit.global.response;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApiResponseTest {

    @Test
    @DisplayName("데이터가 있는 성공 응답")
    void successWithData() {
        ApiResponse<String> response =
                ApiResponse.success("테스트 데이터");

        assertTrue(response.success());
        assertEquals("테스트 데이터", response.data());
        assertNull(response.error());
    }

    @Test
    @DisplayName("데이터가 없는 성공 응답")
    void successWithoutData() {
        ApiResponse<Void> response = ApiResponse.ok();

        assertTrue(response.success());
        assertNull(response.data());
        assertNull(response.error());
    }

    @Test
    @DisplayName("실패 응답 생성")
    void errorResponse() {
        ApiResponse<Void> response =
                ApiResponse.error("NOT_FOUND", "데이터가 없습니다.");

        assertFalse(response.success());
        assertNull(response.data());
        assertNotNull(response.error());
        assertEquals("NOT_FOUND", response.error().code());
        assertEquals("데이터가 없습니다.", response.error().message());
    }
}