package com.theFit.global.response;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        T data,
        ErrorDetail error
) {
    // 데이터가 있는 성공 응답
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, data, null);
    }

    // 데이터가 없는 성공 응답
    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(true, null, null);
    }

    // 실패 응답
    public static ApiResponse<Void> error(
            String code, String message
    ) {
        return new ApiResponse<>(
                false, null, new ErrorDetail(code, message)
        );
    }
}