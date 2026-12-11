package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductDetailResponse;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductDao productDao;

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> getProducts(
            ProductSearchRequest request
    ) {

        return productDao.findProducts(request);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDetailResponse getProduct(Long productId) {

        if (productId == null || productId <= 0) {
            throw new BusinessException(
                    CommonErrorCode.INVALID_INPUT
            );
        }

        ProductResponse product =
                productDao.findById(productId);

        if (product == null) {
            throw new BusinessException(
                    CommonErrorCode.NOT_FOUND
            );
        }

        return ProductDetailResponse.from(
                product,
                productDao.findImagesByProductId(productId)
        );
    }
}