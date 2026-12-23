package com.theFit.domain.wishlist.model.service;

import com.theFit.domain.product.model.dto.ProductResponse;

import java.util.List;

public interface WishlistService {

    List<ProductResponse> getWishlist(Long memberId);

    void addWishlist(Long memberId, Long productId);

    void removeWishlist(Long memberId, Long productId);

    void removeAllWishlists(Long memberId);
}
