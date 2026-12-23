package com.theFit.domain.wishlist.model.dao;

import com.theFit.domain.product.model.dto.ProductResponse;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface WishlistDao {

    List<ProductResponse> findByMemberId(
            @Param("memberId") Long memberId
    );

    String findProductStatus(
            @Param("productId") Long productId
    );

    int insertWishlist(
            @Param("memberId") Long memberId,
            @Param("productId") Long productId
    );

    int deleteWishlist(
            @Param("memberId") Long memberId,
            @Param("productId") Long productId
    );

    int deleteAllWishlists(
            @Param("memberId") Long memberId
    );
}
