package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductDetailResponse;
import com.theFit.domain.product.model.dto.ProductPageResponse;

import java.util.List;

public interface ProductService {

    List<ProductResponse> getProducts(
            ProductSearchRequest request
    );

    ProductPageResponse getProductsPage(ProductSearchRequest request);

    ProductDetailResponse getProduct(Long productId);
}
