package com.theFit.domain.bodyprofile.controller;

import com.theFit.domain.bodyprofile.model.dto.BodyProfileRequest;
import com.theFit.domain.bodyprofile.model.dto.BodyProfileResponse;
import com.theFit.domain.bodyprofile.model.dto.SelectedFittingTypeRequest;
import com.theFit.domain.bodyprofile.model.service.BodyProfileService;
import com.theFit.domain.bodyprofile.model.service.BodyAnalysisService;
import com.theFit.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/members/me/body-profile")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class BodyProfileController {

    private final BodyProfileService bodyProfileService;
    private final BodyAnalysisService bodyAnalysisService;

    // 체형 프로필 조회
    @GetMapping
    public ResponseEntity<ApiResponse<BodyProfileResponse>> getBodyProfile(
            @AuthenticationPrincipal Long memberId
    ) {
        BodyProfileResponse response =
                bodyProfileService.getBodyProfile(memberId);

        return ResponseEntity.ok(
                ApiResponse.success(response)
        );
    }

    // 체형 설문 저장 및 수정
    @PutMapping
    public ResponseEntity<ApiResponse<BodyProfileResponse>> saveBodyProfile(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody BodyProfileRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        bodyProfileService.saveBodyProfile(
                                memberId, request
                        )
                )
        );
    }

    // AI 체형 분석 요청
    @PostMapping("/analysis")
    public ResponseEntity<ApiResponse<BodyProfileResponse>> analyze(
            @AuthenticationPrincipal Long memberId
    ) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        bodyAnalysisService.analyze(memberId)
                )
        );
    }

    // 판정 보류시 사용자가 선택하는 체형 저장
    @PutMapping("/fitting-type")
    public ResponseEntity<ApiResponse<BodyProfileResponse>> selectFittingType(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody SelectedFittingTypeRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        bodyProfileService.selectFittingType(
                                memberId, request.selectedFittingType()
                        )
                )
        );
    }
}