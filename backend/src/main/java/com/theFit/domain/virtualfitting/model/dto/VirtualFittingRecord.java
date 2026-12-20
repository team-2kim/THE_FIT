package com.theFit.domain.virtualfitting.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class VirtualFittingRecord {
    private Long fittingId;
    private Long memberId;
    private Long imageId;
    private String sampleBodyType;
    private String requestId;
    private String status;
    private String resultImageKey;
    private String modelVersion;
    private Boolean isSaved;
    private LocalDateTime savedAt;
    private String errorCode;
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;
}
