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
import com.theFit.domain.cart.model.dto.CartBatchCreateRequest;
import com.theFit.domain.cart.model.dto.CartBatchCreateResponse;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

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
        int nextQuantity = nextQuantity(option, request.productOptionId(), existing,
                request.quantity(), false);
        Long cartItemId = writeCartItem(memberId, request.productOptionId(), nextQuantity, existing);

        return findResponse(memberId, cartItemId);
    }

    @Override
    @Transactional
    public CartBatchCreateResponse addItemsBatch(Long memberId, CartBatchCreateRequest request) {
        requireMember(memberId);
        TreeMap<Long, CartItemCreateRequest> requestsByOptionId = validateBatchRequest(request);

        // Lock options first, one row at a time in stable ID order. The mapper locks only
        // product_options here, avoiding the implicit products/options lock order of a JOIN.
        Map<Long, CartProductOption> optionsById = new TreeMap<>();
        for (Long productOptionId : requestsByOptionId.keySet()) {
            CartProductOption option = cartDao.findProductOptionForUpdate(productOptionId);
            if (option == null) {
                throw optionError(CartErrorCode.PRODUCT_OPTION_NOT_FOUND, productOptionId, null, true);
            }
            optionsById.put(productOptionId, option);
        }

        // Once all option rows are locked, lock their distinct product rows by product ID.
        // Every request follows option ID ASC -> product ID ASC -> cart option ID ASC.
        TreeSet<Long> productIds = new TreeSet<>();
        optionsById.values().forEach(option -> productIds.add(option.getProductId()));
        Map<Long, CartProductOption> productsById = new TreeMap<>();
        for (Long productId : productIds) {
            CartProductOption product = cartDao.findProductForUpdate(productId);
            if (product == null) {
                Long missingOptionId = optionsById.entrySet().stream()
                        .filter(entry -> productId.equals(entry.getValue().getProductId()))
                        .map(Map.Entry::getKey)
                        .findFirst()
                        .orElse(null);
                throw optionError(CartErrorCode.PRODUCT_OPTION_NOT_FOUND, missingOptionId, null, true);
            }
            productsById.put(productId, product);
        }
        for (Map.Entry<Long, CartProductOption> entry : optionsById.entrySet()) {
            CartProductOption option = entry.getValue();
            CartProductOption product = productsById.get(option.getProductId());
            option.setProductName(product.getProductName());
            option.setProductStatus(product.getProductStatus());
            CartErrorCode errorCode = unavailableOptionError(option);
            if (errorCode != null) {
                throw optionError(errorCode, entry.getKey(), option, true);
            }
        }

        // Existing cart rows use the same option-id order as addItem and are all locked before writes.
        Map<Long, CartItem> existingByOptionId = new TreeMap<>();
        Map<Long, Integer> nextQuantities = new TreeMap<>();
        for (Map.Entry<Long, CartItemCreateRequest> entry : requestsByOptionId.entrySet()) {
            Long productOptionId = entry.getKey();
            CartItem existing = cartDao.findByMemberAndProductOptionForUpdate(memberId, productOptionId);
            existingByOptionId.put(productOptionId, existing);
            nextQuantities.put(productOptionId, nextQuantity(
                    optionsById.get(productOptionId),
                    productOptionId,
                    existing,
                    entry.getValue().quantity(),
                    true
            ));
        }

        // No insert/update occurs until every option and combined cart quantity has passed validation.
        long requestedQuantity = 0L;
        for (Map.Entry<Long, CartItemCreateRequest> entry : requestsByOptionId.entrySet()) {
            requestedQuantity = Math.addExact(requestedQuantity, entry.getValue().quantity().longValue());
            writeCartItem(
                    memberId,
                    entry.getKey(),
                    nextQuantities.get(entry.getKey()),
                    existingByOptionId.get(entry.getKey())
            );
        }

        return new CartBatchCreateResponse(requestsByOptionId.size(), requestedQuantity);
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
        requireEnoughStock(option, productOptionId, request.quantity().longValue(), false);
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

    private TreeMap<Long, CartItemCreateRequest> validateBatchRequest(CartBatchCreateRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()
                || request.items().size() > CartBatchCreateRequest.MAX_ITEMS) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }

        TreeMap<Long, CartItemCreateRequest> requestsByOptionId = new TreeMap<>();
        Set<Long> seenOptionIds = new HashSet<>();
        for (CartItemCreateRequest item : request.items()) {
            if (item == null || item.productOptionId() == null || item.productOptionId() <= 0
                    || item.quantity() == null || item.quantity() < 1) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            if (!seenOptionIds.add(item.productOptionId())) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            requestsByOptionId.put(item.productOptionId(), item);
        }
        return requestsByOptionId;
    }

    private CartProductOption requireAvailableOption(Long productOptionId) {
        return lockAvailableOption(productOptionId, false);
    }

    private CartProductOption lockAvailableOption(Long productOptionId, boolean includeContext) {
        CartProductOption option = cartDao.findProductOptionForUpdate(productOptionId);
        if (option == null) {
            throw optionError(CartErrorCode.PRODUCT_OPTION_NOT_FOUND, productOptionId, null, includeContext);
        }
        CartProductOption product = cartDao.findProductForUpdate(option.getProductId());
        if (product == null) {
            throw optionError(CartErrorCode.PRODUCT_OPTION_NOT_FOUND, productOptionId, null, includeContext);
        }
        option.setProductName(product.getProductName());
        option.setProductStatus(product.getProductStatus());
        CartErrorCode errorCode = unavailableOptionError(option);
        if (errorCode != null) {
            throw optionError(errorCode, productOptionId, option, includeContext);
        }
        return option;
    }

    private CartErrorCode unavailableOptionError(CartProductOption option) {
        if (!"ON_SALE".equals(option.getProductStatus())) return CartErrorCode.PRODUCT_NOT_ON_SALE;
        if (!Boolean.TRUE.equals(option.getActive())) return CartErrorCode.PRODUCT_OPTION_INACTIVE;
        if (option.getStockQuantity() == null || option.getStockQuantity() <= 0) {
            return CartErrorCode.PRODUCT_OUT_OF_STOCK;
        }
        return null;
    }

    private int nextQuantity(
            CartProductOption option,
            Long productOptionId,
            CartItem existing,
            Integer requestedQuantity,
            boolean includeContext
    ) {
        long next;
        try {
            next = Math.addExact(existing == null ? 0L : existing.getQuantity().longValue(),
                    requestedQuantity.longValue());
        } catch (ArithmeticException exception) {
            throw optionError(CartErrorCode.INSUFFICIENT_STOCK, productOptionId, option, includeContext);
        }
        requireEnoughStock(option, productOptionId, next, includeContext);
        return Math.toIntExact(next);
    }

    private void requireEnoughStock(
            CartProductOption option,
            Long productOptionId,
            long quantity,
            boolean includeContext
    ) {
        if (quantity > option.getStockQuantity()) {
            throw optionError(CartErrorCode.INSUFFICIENT_STOCK, productOptionId, option, includeContext);
        }
    }

    private Long writeCartItem(Long memberId, Long productOptionId, int quantity, CartItem existing) {
        if (existing == null) {
            CartItem item = new CartItem();
            item.setMemberId(memberId);
            item.setProductOptionId(productOptionId);
            item.setQuantity(quantity);
            cartDao.insert(item);
            return item.getCartItemId();
        }

        int updated = cartDao.updateQuantity(memberId, existing.getCartItemId(), quantity);
        if (updated != 1) throw new BusinessException(CartErrorCode.CART_ITEM_NOT_FOUND);
        return existing.getCartItemId();
    }

    private BusinessException optionError(
            CartErrorCode errorCode,
            Long productOptionId,
            CartProductOption option,
            boolean includeContext
    ) {
        if (!includeContext) return new BusinessException(errorCode);
        String description = option == null
                ? "상품 옵션 ID " + productOptionId
                : "상품 '" + option.getProductName() + "' / 사이즈 " + option.getSize()
                        + " (상품 옵션 ID " + productOptionId + ")";
        return new BusinessException(new ContextualErrorCode(errorCode, errorCode.getMessage()
                + " 실패 항목: " + description + "."));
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

    private record ContextualErrorCode(ErrorCode base, String message) implements ErrorCode {
        @Override
        public HttpStatus getHttpStatus() {
            return base.getHttpStatus();
        }

        @Override
        public String getCode() {
            return base.getCode();
        }

        @Override
        public String getMessage() {
            return message;
        }
    }
}
