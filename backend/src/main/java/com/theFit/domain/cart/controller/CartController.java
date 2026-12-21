package com.theFit.domain.cart.controller;

import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.domain.cart.model.dto.CartItemResponse;
import com.theFit.domain.cart.model.dto.CartItemUpdateRequest;
import com.theFit.domain.cart.model.dto.CartResponse;
import com.theFit.domain.cart.model.dto.CartBatchCreateRequest;
import com.theFit.domain.cart.model.dto.CartBatchCreateResponse;
import com.theFit.domain.cart.model.service.CartService;
import com.theFit.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/cart/items")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Cart", description = "회원별 장바구니 관리 API")
public class CartController {

    private final CartService cartService;

    @GetMapping
    @Operation(
            summary = "장바구니 조회",
            description = "로그인 회원의 장바구니를 최근 등록 순으로 조회합니다. 판매 중단, 비활성 및 재고 부족 항목도 포함합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "장바구니 조회 성공",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "장바구니 조회",
                            value = """
                                    {"success":true,"data":{"items":[{"cartItemId":1,"productId":1,"productOptionId":256,"productName":"오버핏 셔츠","imageUrl":"https://example.com/product.jpg","color":"DEFAULT","size":"M","price":39000,"quantity":2,"stockQuantity":3,"totalPrice":78000,"soldOut":false,"purchasable":true,"unavailableReason":null}],"itemCount":1,"totalQuantity":2,"totalPrice":78000}}
                                    """
                    ))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT")
    })
    public ResponseEntity<ApiResponse<CartResponse>> getItems(
            @AuthenticationPrincipal Long memberId
    ) {
        return ResponseEntity.ok(ApiResponse.success(cartService.getItems(memberId)));
    }

    @PostMapping
    @Operation(
            summary = "장바구니 상품 추가",
            description = "판매 중인 활성 옵션만 추가할 수 있습니다. 같은 옵션은 기존 수량과 합산하며, 실제 상품 재고는 차감하지 않습니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "회원 ID는 JWT에서 가져오며 요청에 포함하지 않습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "기본 옵션 추가",
                            value = "{\"productOptionId\":256,\"quantity\":1}"
                    ))
            )
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201",
                    description = "장바구니 추가 성공",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "추가된 장바구니 항목",
                            value = """
                                    {"success":true,"data":{"cartItemId":1,"productId":1,"productOptionId":256,"productName":"오버핏 셔츠","imageUrl":"https://example.com/product.jpg","color":"DEFAULT","size":"M","price":39000,"quantity":1,"stockQuantity":3,"totalPrice":39000,"soldOut":false,"purchasable":true,"unavailableReason":null}}
                                    """
                    ))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "옵션 ID 또는 수량 입력 오류"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "상품 옵션 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409",
                    description = "판매 중단, 비활성 옵션, 품절 또는 재고 부족",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "재고 부족",
                            value = "{\"success\":false,\"error\":{\"code\":\"INSUFFICIENT_STOCK\",\"message\":\"요청한 수량이 현재 옵션 재고보다 많습니다.\"}}"
                    ))
            )
    })
    public ResponseEntity<ApiResponse<CartItemResponse>> addItem(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CartItemCreateRequest request
    ) {
        CartItemResponse response = cartService.addItem(memberId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @PostMapping("/batch")
    @Operation(
            summary = "착장 상품 일괄 장바구니 등록",
            description = "최대 20개의 서로 다른 상품 옵션을 원자적으로 등록합니다. 같은 회원의 기존 옵션 수량과 합산하며 일부 실패 시 전체 요청을 롤백합니다. 실제 재고는 차감하지 않습니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "items는 비어 있을 수 없고 최대 20개입니다. 동일 productOptionId는 한 요청에 한 번만 포함할 수 있습니다. 회원 ID는 JWT principal에서 가져옵니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "착장 3개 옵션 등록",
                            value = "{\"items\":[{\"productOptionId\":256,\"quantity\":1},{\"productOptionId\":264,\"quantity\":1},{\"productOptionId\":521,\"quantity\":1}]}"
                    ))
            )
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201",
                    description = "모든 옵션 검증과 등록 성공",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "일괄 등록 완료",
                            value = "{\"success\":true,\"data\":{\"itemCount\":3,\"requestedQuantity\":3}}"
                    ))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "빈 요청, 잘못된 옵션/수량, 중복 옵션 또는 20개 초과"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "상품 옵션 없음. 오류 메시지에 옵션 ID를 포함합니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "판매 중단, 비활성 옵션, 품절 또는 요청 수량 재고 부족. 실패 상품명과 옵션 정보를 오류 메시지에 포함합니다.")
    })
    public ResponseEntity<ApiResponse<CartBatchCreateResponse>> addItemsBatch(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CartBatchCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(cartService.addItemsBatch(memberId, request)));
    }

    @PatchMapping("/{cartItemId}")
    @Operation(
            summary = "장바구니 수량 변경",
            description = "요청 수량을 최종 수량으로 설정합니다. 현재 판매 상태와 옵션 재고를 확인하며 실제 재고는 차감하지 않습니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "수량은 변경 후 최종 수량이며 1 이상이어야 합니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "수량 변경",
                            value = "{\"quantity\":3}"
                    ))
            )
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "장바구니 수량 변경 성공",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "수량 변경 결과",
                            value = """
                                    {"success":true,"data":{"cartItemId":1,"productId":1,"productOptionId":256,"productName":"오버핏 셔츠","imageUrl":"https://example.com/product.jpg","color":"DEFAULT","size":"M","price":39000,"quantity":3,"stockQuantity":3,"totalPrice":117000,"soldOut":false,"purchasable":true,"unavailableReason":null}}
                                    """
                    ))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "장바구니 항목 ID 또는 수량 입력 오류"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 장바구니 항목 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "판매 중단, 비활성 옵션, 품절 또는 재고 부족")
    })
    public ResponseEntity<ApiResponse<CartItemResponse>> updateQuantity(
            @AuthenticationPrincipal Long memberId,
            @Parameter(in = ParameterIn.PATH, required = true, description = "장바구니 항목 ID", example = "1")
            @PathVariable Long cartItemId,
            @Valid @RequestBody CartItemUpdateRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                cartService.updateQuantity(memberId, cartItemId, request)
        ));
    }

    @DeleteMapping("/{cartItemId}")
    @Operation(
            summary = "장바구니 항목 삭제",
            description = "본인 장바구니 항목을 삭제합니다. 품절, 비활성 옵션 및 판매 중단 상품도 삭제할 수 있습니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "장바구니 항목 삭제 성공",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "삭제 성공",
                            value = "{\"success\":true}"
                    ))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "장바구니 항목 ID 입력 오류"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 장바구니 항목 없음")
    })
    public ResponseEntity<ApiResponse<Void>> deleteItem(
            @AuthenticationPrincipal Long memberId,
            @Parameter(in = ParameterIn.PATH, required = true, description = "장바구니 항목 ID", example = "1")
            @PathVariable Long cartItemId
    ) {
        cartService.deleteItem(memberId, cartItemId);
        return ResponseEntity.ok(ApiResponse.ok());
    }

    @DeleteMapping
    @Operation(
            summary = "장바구니 비우기",
            description = "로그인 회원의 장바구니만 모두 삭제합니다. 이미 비어 있어도 성공합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "장바구니 비우기 성공",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "비우기 성공",
                            value = "{\"success\":true}"
                    ))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT")
    })
    public ResponseEntity<ApiResponse<Void>> deleteAllItems(
            @AuthenticationPrincipal Long memberId
    ) {
        cartService.deleteAllItems(memberId);
        return ResponseEntity.ok(ApiResponse.ok());
    }
}
