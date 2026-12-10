package com.theFit.domain.memberimage.model.dto;

import java.time.LocalDateTime;

public record MemberImageResponse(

        Long imageId,
        Long memberId,
        String originalFilename,
        String contentType,
        Long fileSize,
        Boolean isActive,
        String imageUrl,
        LocalDateTime createdAt,
        LocalDateTime deletedAt

) {

    public static MemberImageResponse from(
            MemberImage image
    ) {

        return new MemberImageResponse(
                image.getImageId(),
                image.getMemberId(),
                image.getOriginalFilename(),
                image.getContentType(),
                image.getFileSize(),
                image.getIsActive(),
                "/api/members/me/images/active/content",
                image.getCreatedAt(),
                image.getDeletedAt()
        );
    }
}