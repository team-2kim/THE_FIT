package com.theFit.domain.memberimage.model.service;

import com.theFit.domain.memberimage.model.dto.MemberImageContent;
import com.theFit.domain.memberimage.model.dto.MemberImageResponse;

import org.springframework.web.multipart.MultipartFile;

public interface MemberImageService {

    MemberImageResponse upload(
            Long memberId,
            MultipartFile file
    );

    MemberImageResponse getActiveImage(Long memberId);

    MemberImageContent getActiveImageContent(Long memberId);

    MemberImageContent getActiveImageContent(Long memberId, Long imageId);

    void deleteActiveImage(Long memberId);
}
