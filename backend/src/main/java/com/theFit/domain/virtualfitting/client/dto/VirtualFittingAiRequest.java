package com.theFit.domain.virtualfitting.client.dto;

import java.util.List;

public record VirtualFittingAiRequest(
        String requestId,
        Image personImage,
        List<Garment> garments
) {

    public record Image(
            byte[] bytes,
            String contentType
    ) {
    }

    public record Garment(
            Long productId,
            String categoryCode,
            Image image
    ) {
    }
}
