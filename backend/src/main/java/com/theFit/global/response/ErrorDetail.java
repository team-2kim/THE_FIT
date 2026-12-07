package com.theFit.global.response;

public record ErrorDetail(
        String code,
        String message
) {
}