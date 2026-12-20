package com.theFit.domain.product.model.dao;

import com.theFit.domain.product.model.dto.ProductOption;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ProductOptionDao {

    List<ProductOption> findActiveOptionsByProductId(
            @Param("productId") Long productId
    );
}
