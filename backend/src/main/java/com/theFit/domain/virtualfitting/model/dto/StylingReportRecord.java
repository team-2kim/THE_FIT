package com.theFit.domain.virtualfitting.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class StylingReportRecord {
    private Long reportId;
    private Long fittingId;
    private String requestId;
    private String status;
    private String analysisType;
    private String summary;
    private String productAnalyses;
    private String stylingTips;
    private String alternativeSuggestions;
    private String reportVersion;
    private String modelVersion;
    private String errorCode;
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;
}
