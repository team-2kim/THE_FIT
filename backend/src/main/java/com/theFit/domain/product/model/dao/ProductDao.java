package com.theFit.domain.product.model.dao;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProductDao {

    List<ProductResponse> findProducts(
            ProductSearchRequest request
    );
}