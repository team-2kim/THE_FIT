package com.theFit.domain.member.controller;

import com.theFit.domain.member.model.dto.EmailAvailabilityRequest;
import com.theFit.domain.member.model.dto.EmailAvailabilityResponse;
import com.theFit.domain.member.model.dto.MemberResponse;
import com.theFit.domain.member.model.dto.SignupRequest;
import com.theFit.domain.member.model.dto.LoginRequest;
import com.theFit.domain.member.model.dto.LoginResponse;
import com.theFit.domain.member.model.service.MemberService;
import com.theFit.global.response.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<MemberResponse>> signup(
            @Valid @RequestBody SignupRequest request
    ) {
        MemberResponse response = memberService.signup(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping("/email-availability")
    public ResponseEntity<ApiResponse<EmailAvailabilityResponse>>
    checkEmailAvailability(
            @Valid @ModelAttribute EmailAvailabilityRequest request
    ) {

        EmailAvailabilityResponse response =
                memberService.checkEmailAvailability(request);

        return ResponseEntity.ok(
                ApiResponse.success(response)
        );
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(
            @Valid @RequestBody LoginRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(memberService.login(request))
        );
    }
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            Authentication authentication
    ) {
        String tokenId = (String) authentication.getDetails();

        memberService.logout(tokenId);

        return ResponseEntity.ok(ApiResponse.ok());
    }
}