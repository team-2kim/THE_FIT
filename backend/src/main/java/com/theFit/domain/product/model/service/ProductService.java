package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductDetailResponse;

import java.util.List;

public interface ProductService {

    List<ProductResponse> getProducts(
            ProductSearchRequest request
    );

    ProductDetailResponse getProduct(Long productId);
}