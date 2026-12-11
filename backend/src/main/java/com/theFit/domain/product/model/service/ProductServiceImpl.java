package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductDetailResponse;
import com.theFit.domain.product.model.dto.ProductImageResponse;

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
    private final ProductImageService productImageService;

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> getProducts(
            ProductSearchRequest request
    ) {

        List<ProductResponse> products =
                productDao.findProducts(request);

        products.forEach(product ->
                product.setImageUrl(
                        productImageService.resolveImageUrl(
                                product.getImageUrl()
                        )
                )
        );

        return products;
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

        List<ProductImageResponse> images =
                productDao.findImagesByProductId(productId)
                        .stream()
                        .map(image ->
                                new ProductImageResponse(
                                        image.productImageId(),
                                        productImageService.resolveImageUrl(
                                                image.imageUrl()
                                        ),
                                        image.displayOrder()
                                )
                        )
                        .toList();

        String mainImageUrl = images.stream()
                .filter(image -> image.displayOrder() == 0)
                .map(ProductImageResponse::imageUrl)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(null);

        product.setImageUrl(mainImageUrl);

        return ProductDetailResponse.from(
                product,
                images
        );
    }
}