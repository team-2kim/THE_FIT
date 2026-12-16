package com.theFit.domain.virtualfitting.controller;

import com.theFit.domain.virtualfitting.model.dto.StylingReportCreateResponse;
import com.theFit.domain.virtualfitting.model.dto.StylingReportResponse;
import com.theFit.domain.virtualfitting.model.service.StylingReportService;
import com.theFit.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/virtual-fittings/{fittingId}/styling-report")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Styling Report", description = "AI 스타일링 리포트 생성 및 조회")
public class StylingReportController {
    private final StylingReportService stylingReportService;

    @Operation(summary = "스타일링 리포트 생성 요청",
            description = "완료된 본인 가상 피팅에 대한 비동기 리포트를 요청합니다. 진행 중 요청은 재사용하고 완료 리포트는 캐시 결과를 반환합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "리포트 생성 요청 접수"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "기존 완료 리포트 재사용"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "피팅 또는 체형 프로필 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "피팅 또는 체형 분석 미완료"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "체형 또는 상품 데이터 오류"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "작업 대기열 포화 또는 AI 서버 사용 불가")
    })
    @PostMapping
    public ResponseEntity<ApiResponse<StylingReportCreateResponse>> create(
            @AuthenticationPrincipal Long memberId,
            @Parameter(in = ParameterIn.PATH, required = true, description = "가상 피팅 ID")
            @PathVariable Long fittingId
    ) {
        StylingReportCreateResponse response = stylingReportService.create(memberId, fittingId);
        HttpStatus status = "COMPLETED".equals(response.status()) ? HttpStatus.OK : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).body(ApiResponse.success(response));
    }

    @Operation(summary = "스타일링 리포트 상태 및 결과 조회",
            description = "비동기 처리 상태와 완료 결과를 반환합니다. FAILED 상태도 조회 성공은 HTTP 200입니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "리포트 상태 및 결과"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 피팅 또는 해당 리포트 없음")
    })
    @GetMapping
    public ResponseEntity<ApiResponse<StylingReportResponse>> get(
            @AuthenticationPrincipal Long memberId,
            @Parameter(in = ParameterIn.PATH, required = true, description = "가상 피팅 ID")
            @PathVariable Long fittingId
    ) {
        return ResponseEntity.ok(ApiResponse.success(stylingReportService.get(memberId, fittingId)));
    }
}
