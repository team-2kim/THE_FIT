package com.theFit.domain.virtualfitting.client.dto;

public record VirtualFittingAiResult(
        String requestId,
        String modelVersion,
        byte[] imageBytes
) {
}
