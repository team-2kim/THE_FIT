package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dao.ProductOptionDao;
import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductDetailResponse;
import com.theFit.domain.product.model.dto.ProductImageResponse;
import com.theFit.domain.product.model.dto.ProductOption;
import com.theFit.domain.product.model.dto.ProductOptionResponse;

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
    private final ProductOptionDao productOptionDao;
    private final ProductImageService productImageService;

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> getProducts(
            ProductSearchRequest request
    ) {

        List<ProductResponse> products =
                productDao.findProducts(request);

        products.forEach(product -> {
            Long stockQuantity = product.getStockQuantity() == null
                    ? 0L
                    : product.getStockQuantity();
            product.setStockQuantity(stockQuantity);
            product.setSoldOut(stockQuantity <= 0);
            product.setImageUrl(
                    productImageService.resolveImageUrl(
                            product.getImageUrl()
                    )
            );
        });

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

        List<ProductOption> activeOptions = productOptionDao
                .findActiveOptionsByProductId(productId);
        if (activeOptions == null) {
            activeOptions = List.of();
        }

        List<ProductOptionResponse> options = activeOptions.stream()
                .map(ProductOptionResponse::from)
                .toList();

        long stockQuantity = 0L;
        for (ProductOptionResponse option : options) {
            stockQuantity = Math.addExact(stockQuantity, option.stockQuantity());
        }
        product.setStockQuantity(stockQuantity);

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
                images,
                options
        );
    }
}
