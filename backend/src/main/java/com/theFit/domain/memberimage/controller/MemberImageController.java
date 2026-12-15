package com.theFit.domain.memberimage.controller;

import com.theFit.domain.memberimage.model.dto.MemberImageContent;
import com.theFit.domain.memberimage.model.dto.MemberImageResponse;
import com.theFit.domain.memberimage.model.service.MemberImageService;
import com.theFit.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/members/me/images")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class MemberImageController {

    private final MemberImageService memberImageService;

    // 전신사진 등록 및 교체
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<MemberImageResponse>> upload(
            @AuthenticationPrincipal Long memberId,
            @RequestParam("file") MultipartFile file
    ) {

        MemberImageResponse response =
                memberImageService.upload(memberId, file);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    // 활성 전신사진 정보 조회
    @GetMapping("/active")
    public ResponseEntity<ApiResponse<MemberImageResponse>> getActiveImage(
            @AuthenticationPrincipal Long memberId
    ) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        memberImageService.getActiveImage(memberId)
                )
        );
    }

    // 활성 전신사진 원본 조회
    @GetMapping("/active/content")
    public ResponseEntity<ByteArrayResource> getActiveImageContent(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) Long imageId
    ) {

        MemberImageContent content =
                imageId == null
                        ? memberImageService.getActiveImageContent(memberId)
                        : memberImageService.getActiveImageContent(memberId, imageId);

        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                content.contentType()
                        )
                )
                .contentLength(content.bytes().length)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(new ByteArrayResource(content.bytes()));
    }

    // 활성 전신사진 삭제
    @DeleteMapping("/active")
    public ResponseEntity<ApiResponse<Void>> deleteActiveImage(
            @AuthenticationPrincipal Long memberId
    ) {

        memberImageService.deleteActiveImage(memberId);

        return ResponseEntity.ok(ApiResponse.ok());
    }
}
