package com.theFit.domain.virtualfitting.controller;

import com.theFit.domain.virtualfitting.model.dto.VirtualFittingArchivePageResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingSaveResponse;
import com.theFit.domain.virtualfitting.model.service.VirtualFittingArchiveService;
import com.theFit.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/virtual-fittings")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Virtual Fitting Archive", description = "가상 피팅 보관함 저장, 조회 및 삭제")
public class VirtualFittingArchiveController {
    private final VirtualFittingArchiveService archiveService;

    @Operation(summary = "가상 피팅 결과 저장", description = "완료된 본인 피팅 결과를 보관함에 저장합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "저장 상태"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않거나 본인 소유가 아닌 피팅"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "피팅 미완료")
    })
    @PutMapping("/{fittingId}/save")
    public ApiResponse<VirtualFittingSaveResponse> save(
            @AuthenticationPrincipal Long memberId,
            @Parameter(in = ParameterIn.PATH, required = true, description = "가상 피팅 ID")
            @PathVariable Long fittingId
    ) {
        return ApiResponse.success(archiveService.save(memberId, fittingId));
    }

    @Operation(summary = "가상 피팅 결과 저장 해제", description = "본인 피팅 결과를 보관함에서 해제합니다. 이미 해제된 결과도 정상 응답합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "저장 해제 상태"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않거나 본인 소유가 아닌 피팅")
    })
    @DeleteMapping("/{fittingId}/save")
    public ApiResponse<VirtualFittingSaveResponse> unsave(
            @AuthenticationPrincipal Long memberId,
            @Parameter(in = ParameterIn.PATH, required = true, description = "가상 피팅 ID")
            @PathVariable Long fittingId
    ) {
        return ApiResponse.success(archiveService.unsave(memberId, fittingId));
    }

    @Operation(summary = "피팅 보관함 조회", description = "완료 및 저장된 본인 피팅을 보관 시각 최신순으로 페이지 조회합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "페이지별 보관함 항목과 임시 이미지 URL"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "페이지 번호 또는 크기 오류"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요")
    })
    @GetMapping("/saved")
    public ApiResponse<VirtualFittingArchivePageResponse> getSaved(
            @AuthenticationPrincipal Long memberId,
            @Parameter(description = "1부터 시작하는 페이지 번호", example = "1")
            @RequestParam(defaultValue = "1") @Min(1) @Max(100000) int page,
            @Parameter(description = "페이지 크기(1~100)", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return ApiResponse.success(archiveService.getSaved(memberId, page, size));
    }

    @Operation(summary = "가상 피팅 결과 삭제", description = "본인 피팅 결과를 soft delete 합니다. 진행 중인 피팅 또는 리포트는 삭제할 수 없습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "삭제 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않거나 본인 소유가 아닌 피팅"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "피팅 또는 스타일링 리포트 처리 중")
    })
    @DeleteMapping("/{fittingId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal Long memberId,
            @Parameter(in = ParameterIn.PATH, required = true, description = "가상 피팅 ID")
            @PathVariable Long fittingId
    ) {
        archiveService.delete(memberId, fittingId);
        return ApiResponse.ok();
    }
}
