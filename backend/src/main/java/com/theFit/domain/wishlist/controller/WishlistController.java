package com.theFit.domain.wishlist.controller;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.wishlist.model.service.WishlistService;
import com.theFit.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/wishlists")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Wishlist", description = "찜 관리 API")
public class WishlistController {

    private final WishlistService wishlistService;

    @Operation(summary = "찜 목록 조회")
    @GetMapping
    public ResponseEntity<ApiResponse<List<ProductResponse>>> getWishlist(
            @AuthenticationPrincipal Long memberId
    ) {

        List<ProductResponse> response =
                wishlistService.getWishlist(memberId);

        return ResponseEntity.ok(
                ApiResponse.success(response)
        );
    }

    @Operation(summary = "찜 등록")
    @PutMapping("/{productId}")
    public ResponseEntity<ApiResponse<Void>> addWishlist(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long productId
    ) {

        wishlistService.addWishlist(memberId, productId);

        return ResponseEntity.ok(ApiResponse.ok());
    }

    @Operation(summary = "찜 해제")
    @DeleteMapping("/{productId}")
    public ResponseEntity<ApiResponse<Void>> removeWishlist(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long productId
    ) {

        wishlistService.removeWishlist(memberId, productId);

        return ResponseEntity.ok(ApiResponse.ok());
    }

    @Operation(
            summary = "찜 전체 해제",
            description = "JWT 인증 회원의 찜 상품을 모두 해제합니다. 다른 회원의 찜 목록은 변경하지 않으며, 빈 목록에 반복 요청해도 안전합니다."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "찜 전체 해제 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 유효하지 않은 JWT")
    })
    @DeleteMapping
    public ResponseEntity<ApiResponse<Void>> removeAllWishlists(
            @AuthenticationPrincipal Long memberId
    ) {
        wishlistService.removeAllWishlists(memberId);
        return ResponseEntity.ok(ApiResponse.ok());
    }
}
