package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.model.dto.StylingReportCreateResponse;
import com.theFit.domain.virtualfitting.model.dto.StylingReportResponse;

public interface StylingReportService {
    StylingReportCreateResponse create(Long memberId, Long fittingId);

    StylingReportResponse get(Long memberId, Long fittingId);
}
