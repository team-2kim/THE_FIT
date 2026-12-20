package com.theFit.domain.virtualfitting.model.dto;

import java.time.LocalDateTime;
import java.util.List;
import io.swagger.v3.oas.annotations.media.Schema;

public record VirtualFittingResponse(
        @Schema(description = "가상 피팅 식별자", example = "501")
        Long fittingId,
        @Schema(description = "PENDING, PROCESSING, COMPLETED 또는 FAILED", example = "COMPLETED")
        String status,
        @Schema(description = "요청 순서대로 정렬된 피팅 상품 목록")
        List<Product> products,
        @Schema(description = "피팅에 사용한 회원 전신사진 식별자 (샘플 모델일 경우 null)", example = "32")
        Long originalImageId,
        @Schema(description = "원본 회원 사진의 인증 콘텐츠 URL 또는 샘플 모델의 공개 이미지 경로")
        String originalImageUrl,
        @Schema(description = "COMPLETED 상태에서만 발급되는 임시 결과 이미지 URL")
        String resultImageUrl,
        @Schema(description = "AI 모델 버전", example = "VTO_V1")
        String modelVersion,
        @Schema(description = "코디 보관 여부", example = "false")
        Boolean isSaved,
        @Schema(description = "코디 보관 시각", example = "2026-12-16T10:00:00")
        LocalDateTime savedAt,
        @Schema(description = "FAILED 상태의 비동기 처리 오류 코드", example = "VIRTUAL_FITTING_TIMEOUT")
        String errorCode,
        @Schema(description = "요청 생성 시각", example = "2026-12-16T00:00:00")
        LocalDateTime createdAt,
        @Schema(description = "완료 또는 실패 처리 시각", example = "2026-12-16T00:00:35")
        LocalDateTime completedAt
) {
    public record Product(
            @Schema(description = "상품 식별자", example = "101")
            Long productId,
            @Schema(description = "상품명", example = "베이직 셔츠")
            String productName,
            @Schema(description = "현재 상품 가격(원)", example = "59000")
            Integer price,
            @Schema(description = "대표 상품 이미지 URL")
            String imageUrl,
            @Schema(description = "AI 의류 분류", example = "TOP")
            GarmentCategory garmentCategory,
            @Schema(description = "AI 전달 순서(0부터 시작)", example = "0")
            Integer displayOrder
    ) {
    }
}
