package com.theFit.domain.product.model.dao;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductImageResponse;
import com.theFit.domain.product.model.dto.VirtualFittingProductCandidate;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProductDao {

    List<ProductResponse> findProducts(
            ProductSearchRequest request
    );

    long countProducts(ProductSearchRequest request);

    ProductResponse findById(
            @Param("productId") Long productId
    );

    List<ProductImageResponse> findImagesByProductId(
            @Param("productId") Long productId
    );

    List<VirtualFittingProductCandidate> findVirtualFittingCandidates(
            @Param("productIds") List<Long> productIds
    );
}
