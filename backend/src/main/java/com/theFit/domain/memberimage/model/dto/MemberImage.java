package com.theFit.domain.memberimage.model.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class MemberImage {

    private Long imageId;
    private Long memberId;

    private String imageKey;
    private String originalFilename;
    private String contentType;

    private Long fileSize;
    private Boolean isActive;

    private LocalDateTime createdAt;
    private LocalDateTime deletedAt;
}