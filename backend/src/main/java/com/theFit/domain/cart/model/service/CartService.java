package com.theFit.domain.cart.model.service;

import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.domain.cart.model.dto.CartItemResponse;
import com.theFit.domain.cart.model.dto.CartItemUpdateRequest;
import com.theFit.domain.cart.model.dto.CartBatchCreateRequest;
import com.theFit.domain.cart.model.dto.CartBatchCreateResponse;
import com.theFit.domain.cart.model.dto.CartResponse;

public interface CartService {

    CartResponse getItems(Long memberId);

    CartItemResponse addItem(Long memberId, CartItemCreateRequest request);

    CartBatchCreateResponse addItemsBatch(Long memberId, CartBatchCreateRequest request);

    CartItemResponse updateQuantity(
            Long memberId,
            Long cartItemId,
            CartItemUpdateRequest request
    );

    void deleteItem(Long memberId, Long cartItemId);

    void deleteAllItems(Long memberId);
}
