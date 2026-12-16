package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest;

import java.util.List;

public record StylingReportContext(
        Long fittingId,
        Long memberId,
        String resultImageKey,
        StylingReportAiRequest.BodyProfile bodyProfile,
        List<StylingReportAiRequest.Product> products
) {
}
