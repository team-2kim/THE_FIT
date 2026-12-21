package com.theFit.domain.cart.model.service;

import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.cart.model.dao.CartDao;
import com.theFit.domain.cart.model.dto.CartItem;
import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.domain.cart.model.dto.CartItemResponse;
import com.theFit.domain.cart.model.dto.CartItemUpdateRequest;
import com.theFit.domain.cart.model.dto.CartProductOption;
import com.theFit.domain.cart.model.dto.CartResponse;
import com.theFit.domain.cart.model.dto.CartUnavailableReason;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {

    private final CartDao cartDao;
    private final ProductImageService productImageService;

    @Override
    @Transactional(readOnly = true)
    public CartResponse getItems(Long memberId) {
        requireMember(memberId);

        List<CartItemResponse> items = new ArrayList<>();
        long totalQuantity = 0L;
        long totalPrice = 0L;

        for (CartItem item : cartDao.findByMemberId(memberId)) {
            CartItemResponse response = toResponse(item);
            items.add(response);
            try {
                totalQuantity = Math.addExact(totalQuantity, item.getQuantity().longValue());
                if (response.purchasable()) {
                    totalPrice = Math.addExact(totalPrice, response.totalPrice());
                }
            } catch (ArithmeticException exception) {
                throw new BusinessException(CartErrorCode.CART_TOTAL_OVERFLOW);
            }
        }

        return new CartResponse(items, items.size(), totalQuantity, totalPrice);
    }

    @Override
    @Transactional
    public CartItemResponse addItem(Long memberId, CartItemCreateRequest request) {
        requireMember(memberId);
        if (request == null || request.productOptionId() == null || request.productOptionId() <= 0
                || request.quantity() == null || request.quantity() < 1) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }

        CartProductOption option = requireAvailableOption(request.productOptionId());
        CartItem existing = cartDao.findByMemberAndProductOptionForUpdate(
                memberId, request.productOptionId()
        );
        long nextQuantity = (existing == null ? 0L : existing.getQuantity().longValue())
                + request.quantity().longValue();
        requireEnoughStock(option, nextQuantity);

        Long cartItemId;
        if (existing == null) {
            CartItem item = new CartItem();
            item.setMemberId(memberId);
            item.setProductOptionId(request.productOptionId());
            item.setQuantity(request.quantity());
            cartDao.insert(item);
            cartItemId = item.getCartItemId();
        } else {
            int updated = cartDao.updateQuantity(memberId, existing.getCartItemId(), (int) nextQuantity);
            if (updated != 1) {
                throw new BusinessException(CartErrorCode.CART_ITEM_NOT_FOUND);
            }
            cartItemId = existing.getCartItemId();
        }

        return findResponse(memberId, cartItemId);
    }

    @Override
    @Transactional
    public CartItemResponse updateQuantity(
            Long memberId,
            Long cartItemId,
            CartItemUpdateRequest request
    ) {
        requireMember(memberId);
        requirePositiveCartItemId(cartItemId);
        if (request == null || request.quantity() == null || request.quantity() < 1) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }

        Long productOptionId = cartDao.findProductOptionIdByMemberAndCartItemId(
                memberId, cartItemId
        );
        if (productOptionId == null) {
            throw new BusinessException(CartErrorCode.CART_ITEM_NOT_FOUND);
        }

        CartProductOption option = requireAvailableOption(productOptionId);
        CartItem lockedItem = cartDao.findForUpdateByMemberAndCartItemId(memberId, cartItemId);
        if (lockedItem == null) {
            throw new BusinessException(CartErrorCode.CART_ITEM_NOT_FOUND);
        }
        requireEnoughStock(option, request.quantity().longValue());
        if (lockedItem.getQuantity().equals(request.quantity())) {
            return findResponse(memberId, cartItemId);
        }

        int updated = cartDao.updateQuantity(memberId, cartItemId, request.quantity());
        if (updated != 1) {
            throw new BusinessException(CartErrorCode.CART_ITEM_NOT_FOUND);
        }

        return findResponse(memberId, cartItemId);
    }

    @Override
    @Transactional
    public void deleteItem(Long memberId, Long cartItemId) {
        requireMember(memberId);
        requirePositiveCartItemId(cartItemId);
        if (cartDao.deleteByMemberAndCartItemId(memberId, cartItemId) != 1) {
            throw new BusinessException(CartErrorCode.CART_ITEM_NOT_FOUND);
        }
    }

    @Override
    @Transactional
    public void deleteAllItems(Long memberId) {
        requireMember(memberId);
        cartDao.deleteAllByMemberId(memberId);
    }

    private CartProductOption requireAvailableOption(Long productOptionId) {
        CartProductOption option = cartDao.findProductOptionForUpdate(productOptionId);
        if (option == null) {
            throw new BusinessException(CartErrorCode.PRODUCT_OPTION_NOT_FOUND);
        }
        if (!"ON_SALE".equals(option.getProductStatus())) {
            throw new BusinessException(CartErrorCode.PRODUCT_NOT_ON_SALE);
        }
        if (!Boolean.TRUE.equals(option.getActive())) {
            throw new BusinessException(CartErrorCode.PRODUCT_OPTION_INACTIVE);
        }
        if (option.getStockQuantity() == null || option.getStockQuantity() <= 0) {
            throw new BusinessException(CartErrorCode.PRODUCT_OUT_OF_STOCK);
        }
        return option;
    }

    private void requireEnoughStock(CartProductOption option, long quantity) {
        if (quantity > option.getStockQuantity()) {
            throw new BusinessException(CartErrorCode.INSUFFICIENT_STOCK);
        }
    }

    private CartItemResponse findResponse(Long memberId, Long cartItemId) {
        CartItem item = cartDao.findByMemberAndCartItemId(memberId, cartItemId);
        if (item == null) {
            throw new BusinessException(CartErrorCode.CART_ITEM_NOT_FOUND);
        }
        return toResponse(item);
    }

    private CartItemResponse toResponse(CartItem item) {
        int stockQuantity = item.getStockQuantity() == null ? 0 : item.getStockQuantity();
        long totalPrice;
        try {
            totalPrice = Math.multiplyExact(item.getPrice().longValue(), item.getQuantity().longValue());
        } catch (ArithmeticException exception) {
            throw new BusinessException(CartErrorCode.CART_TOTAL_OVERFLOW);
        }

        CartUnavailableReason reason = unavailableReason(item, stockQuantity);
        return new CartItemResponse(
                item.getCartItemId(),
                item.getProductId(),
                item.getProductOptionId(),
                item.getProductName(),
                productImageService.resolveImageUrl(item.getImageKey()),
                item.getColor(),
                item.getSize(),
                item.getPrice(),
                item.getQuantity(),
                stockQuantity,
                totalPrice,
                stockQuantity == 0,
                reason == null,
                reason
        );
    }

    private CartUnavailableReason unavailableReason(CartItem item, int stockQuantity) {
        if (!"ON_SALE".equals(item.getProductStatus())) {
            return CartUnavailableReason.PRODUCT_OFF_SALE;
        }
        if (!Boolean.TRUE.equals(item.getOptionActive())) {
            return CartUnavailableReason.OPTION_INACTIVE;
        }
        if (stockQuantity == 0) {
            return CartUnavailableReason.SOLD_OUT;
        }
        if (item.getQuantity() > stockQuantity) {
            return CartUnavailableReason.INSUFFICIENT_STOCK;
        }
        return null;
    }

    private void requireMember(Long memberId) {
        if (memberId == null || memberId <= 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
    }

    private void requirePositiveCartItemId(Long cartItemId) {
        if (cartItemId == null || cartItemId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }
}
