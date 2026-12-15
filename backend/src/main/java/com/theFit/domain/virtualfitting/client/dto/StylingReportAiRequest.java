package com.theFit.domain.virtualfitting.client.dto;

import java.util.List;

public record StylingReportAiRequest(
        String requestId,
        Long fittingId,
        BodyProfile bodyProfile,
        List<Product> products,
        byte[] fittingImage
) {

    public record BodyProfile(
            String classificationVersion,
            String classificationStatus,
            String bodyType,
            List<String> bodyTags,
            String analysisText
    ) {
    }

    public record Product(
            Long productId,
            String productName,
            String categoryCode,
            String styleCode,
            String description,
            String fit,
            String length,
            String neckline,
            String material
    ) {
    }
}
