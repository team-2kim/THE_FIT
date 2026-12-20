package com.theFit.domain.virtualfitting.model.dto;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class VirtualFittingRequestItem {
    private Long fittingId;
    private Long imageId;
    private String sampleBodyType;
    private Long productId;
    private Integer displayOrder;
    private String status;
    private LocalDateTime createdAt;
}
