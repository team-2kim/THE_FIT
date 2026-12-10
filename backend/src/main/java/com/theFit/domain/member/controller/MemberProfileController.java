package com.theFit.domain.member.controller;

import com.theFit.domain.member.model.dto.*;
import com.theFit.domain.member.model.service.MemberService;
import com.theFit.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class MemberProfileController {

    private final MemberService memberService;

    // 회원정보 조회
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<MemberResponse>> getMyInfo(
            @AuthenticationPrincipal Long memberId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        memberService.getMyInfo(memberId)
                )
        );
    }

    // 회원정보 수정
    @PatchMapping("/me")
    public ResponseEntity<ApiResponse<MemberResponse>> updateMyInfo(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody MemberUpdateRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        memberService.updateMyInfo(memberId, request)
                )
        );
    }

    // 비밀번호 변경
    @PatchMapping("/me/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody PasswordChangeRequest request,
            Authentication authentication
    ) {
        memberService.changePassword(
                memberId,
                request,
                (String) authentication.getDetails()
        );

        return ResponseEntity.ok(ApiResponse.ok());
    }

    // 회원 탈퇴
    @DeleteMapping("/me")
    public ResponseEntity<ApiResponse<Void>> withdraw(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody WithdrawRequest request,
            Authentication authentication
    ) {
        memberService.withdraw(
                memberId,
                request,
                (String) authentication.getDetails()
        );

        return ResponseEntity.ok(ApiResponse.ok());
    }
}