package com.theFit.domain.product.controller;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductDetailResponse;
import com.theFit.domain.product.model.service.ProductService;

import com.theFit.global.response.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProductResponse>>>
    getProducts(
            @Valid @ModelAttribute ProductSearchRequest request
    ) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        productService.getProducts(request)
                )
        );
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ApiResponse<ProductDetailResponse>>
    getProduct(
            @PathVariable Long productId
    ) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        productService.getProduct(productId)
                )
        );
    }
}