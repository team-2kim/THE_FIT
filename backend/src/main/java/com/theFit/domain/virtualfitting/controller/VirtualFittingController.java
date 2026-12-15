package com.theFit.domain.virtualfitting.controller;

import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingRequest;
import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.service.VirtualFittingService;
import com.theFit.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/virtual-fittings")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Virtual Fitting", description = "AI 가상 피팅 생성 및 결과 조회")
public class VirtualFittingController {
    private final VirtualFittingService virtualFittingService;

    @Operation(
            summary = "AI 가상 피팅 생성 요청",
            description = "선택 상품을 검증하고 비동기 피팅 작업을 접수합니다. 같은 회원의 동일 조합 작업이 진행 중이면 기존 요청을 반환하며, 활성 작업이 10개면 새 요청을 제한합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "요청 접수(PENDING)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "요청 형식 또는 상품 ID 오류"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "전신사진, 상품 또는 상품 이미지 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "판매 중단 또는 품절 상품"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "지원하지 않는 의류 분류 또는 상품 조합"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "활성 피팅 작업 10개 도달, 잠시 후 재시도 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "회원 결과 S3 버킷 미설정 또는 서버 오류")
    })
    @PostMapping
    public ResponseEntity<ApiResponse<CreateVirtualFittingResponse>> create(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CreateVirtualFittingRequest request
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(
                ApiResponse.success(virtualFittingService.create(memberId, request))
        );
    }

    @Operation(
            summary = "가상 피팅 상태 및 결과 조회",
            description = "본인 피팅 작업의 상태와 선택 상품을 조회합니다. 완료 상태에서만 결과 Presigned URL을 반환합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "피팅 상태 조회 성공(FAILED 상태도 200)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않거나 본인 소유가 아닌 피팅")
    })
    @GetMapping("/{fittingId}")
    public ResponseEntity<ApiResponse<VirtualFittingResponse>> get(
            @AuthenticationPrincipal Long memberId,
            @Parameter(in = ParameterIn.PATH, description = "가상 피팅 ID", required = true)
            @PathVariable Long fittingId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(virtualFittingService.get(memberId, fittingId))
        );
    }
}
