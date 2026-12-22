package com.theFit.domain.address.controller;

import com.theFit.domain.address.model.dto.AddressCreateRequest;
import com.theFit.domain.address.model.dto.AddressResponse;
import com.theFit.domain.address.model.dto.AddressUpdateRequest;
import com.theFit.domain.address.model.service.AddressService;
import com.theFit.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/addresses")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Address", description = "로그인 회원의 배송지 관리 API")
public class AddressController {

    private final AddressService addressService;

    @PostMapping
    @Operation(
            summary = "배송지 등록",
            description = "첫 배송지는 요청값과 관계없이 기본 배송지로 지정합니다. 이후 isDefault=true이면 기존 기본 배송지를 교체합니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            value = "{\"addressName\":\"집\",\"recipientName\":\"홍길동\",\"recipientPhone\":\"010-1234-5678\",\"postalCode\":\"06236\",\"address\":\"서울특별시 강남구 테헤란로 123\",\"addressDetail\":\"101동 1001호\",\"isDefault\":true}"
                    ))
            )
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "배송지 등록 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "필수값 또는 전화번호·우편번호 입력 오류"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT")
    })
    public ResponseEntity<ApiResponse<AddressResponse>> createAddress(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody AddressCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(addressService.createAddress(memberId, request)));
    }

    @GetMapping
    @Operation(summary = "배송지 목록 조회", description = "기본 배송지, 최근 등록 순으로 본인 배송지만 조회합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "배송지 목록 조회 성공. 배송지가 없으면 빈 배열을 반환합니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT")
    })
    public ResponseEntity<ApiResponse<List<AddressResponse>>> getAddresses(
            @AuthenticationPrincipal Long memberId
    ) {
        return ResponseEntity.ok(ApiResponse.success(addressService.getAddresses(memberId)));
    }

    @GetMapping("/{addressId}")
    @Operation(summary = "배송지 상세 조회", description = "addressId와 로그인 회원 ID가 모두 일치하는 배송지 한 건을 조회합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "배송지 조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "addressId는 양수여야 합니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "배송지를 찾을 수 없음")
    })
    public ResponseEntity<ApiResponse<AddressResponse>> getAddress(
            @AuthenticationPrincipal Long memberId,
            @Parameter(example = "1") @Positive @PathVariable Long addressId
    ) {
        return ResponseEntity.ok(ApiResponse.success(addressService.getAddress(memberId, addressId)));
    }

    @PatchMapping("/{addressId}")
    @Operation(
            summary = "배송지 수정",
            description = "전달한 필드만 수정합니다. 배송지명과 수령인 이름은 공백이 아니며 50자 이하, 연락처는 국내 전화 형식으로 20자 이하, 우편번호는 숫자 5자리, 주소는 255자 이하, 상세 주소는 255자 이하여야 합니다. addressDetail은 생략 시 유지되고 null 또는 빈 문자열이면 제거됩니다. isDefault 생략은 현재 상태 유지이며 기본 배송지를 false로 직접 해제할 수 없습니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            value = "{\"addressName\":\"우리집\",\"addressDetail\":\"102동 1203호\"}"
                    ))
            )
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "배송지 수정 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 필드 입력"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "배송지를 찾을 수 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "기본 배송지를 직접 해제할 수 없음")
    })
    public ResponseEntity<ApiResponse<AddressResponse>> updateAddress(
            @AuthenticationPrincipal Long memberId,
            @Parameter(example = "1") @Positive @PathVariable Long addressId,
            @Valid @RequestBody AddressUpdateRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                addressService.updateAddress(memberId, addressId, request)
        ));
    }

    @DeleteMapping("/{addressId}")
    @Operation(summary = "배송지 삭제", description = "본인 배송지만 삭제합니다. 기본 배송지 삭제 시 가장 최근에 등록된 남은 배송지를 기본 배송지로 지정합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "배송지 삭제 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "addressId는 양수여야 합니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "배송지를 찾을 수 없음")
    })
    public ResponseEntity<ApiResponse<Void>> deleteAddress(
            @AuthenticationPrincipal Long memberId,
            @Parameter(example = "1") @Positive @PathVariable Long addressId
    ) {
        addressService.deleteAddress(memberId, addressId);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @PatchMapping("/{addressId}/default")
    @Operation(summary = "기본 배송지 지정", description = "요청 본문 없이 본인 배송지를 기본 배송지로 지정합니다. 같은 요청을 반복해도 한 건만 기본으로 유지됩니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "기본 배송지 변경 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "addressId는 양수여야 합니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "배송지를 찾을 수 없음")
    })
    public ResponseEntity<ApiResponse<AddressResponse>> setDefaultAddress(
            @AuthenticationPrincipal Long memberId,
            @Parameter(example = "1") @Positive @PathVariable Long addressId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                addressService.setDefaultAddress(memberId, addressId)
        ));
    }
}
