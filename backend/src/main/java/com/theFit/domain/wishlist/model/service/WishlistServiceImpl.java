package com.theFit.domain.wishlist.model.service;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.domain.wishlist.exception.WishlistErrorCode;
import com.theFit.domain.wishlist.model.dao.WishlistDao;
import com.theFit.global.exception.BusinessException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class WishlistServiceImpl implements WishlistService {

    private final WishlistDao wishlistDao;
    private final ProductImageService productImageService;

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> getWishlist(Long memberId) {

        List<ProductResponse> products =
                wishlistDao.findByMemberId(memberId);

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
    @Transactional
    public void addWishlist(Long memberId, Long productId) {

        String status = wishlistDao.findProductStatus(productId);

        if (status == null) {
            throw new BusinessException(
                    WishlistErrorCode.PRODUCT_NOT_FOUND
            );
        }

        if (!"ON_SALE".equals(status)) {
            throw new BusinessException(
                    WishlistErrorCode.PRODUCT_NOT_ON_SALE
            );
        }

        wishlistDao.insertWishlist(memberId, productId);
    }

    @Override
    @Transactional
    public void removeWishlist(Long memberId, Long productId) {

        wishlistDao.deleteWishlist(memberId, productId);
    }

    @Override
    @Transactional
    public void removeAllWishlists(Long memberId) {
        wishlistDao.deleteAllWishlists(memberId);
    }
}
