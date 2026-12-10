package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;

import java.util.List;

public interface ProductService {

    List<ProductResponse> getProducts(
            ProductSearchRequest request
    );
}