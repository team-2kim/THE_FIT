package com.theFit.domain.virtualfitting.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "가상 피팅 보관함 페이지")
public record VirtualFittingArchivePageResponse(
        @Schema(description = "현재 페이지의 저장된 코디")
        List<SavedVirtualFittingResponse> items,
        @Schema(description = "현재 페이지 번호(1부터 시작)", example = "1")
        int page,
        @Schema(description = "페이지 크기", example = "20")
        int size,
        @Schema(description = "전체 저장 코디 수", example = "37")
        long totalElements,
        @Schema(description = "전체 페이지 수", example = "2")
        int totalPages
) {
}
