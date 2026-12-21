export function isCartItemPurchasable(item) {
    return item?.purchasable === true;
}

export function createCartItemRequest(productOptionId, canPurchase) {
    if (!canPurchase || productOptionId === null || productOptionId === undefined) return null;
    return { productOptionId, quantity: 1 };
}

export function cartUnavailableMessage(item) {
    const messages = {
        PRODUCT_OFF_SALE: '판매가 중단된 상품입니다.',
        OPTION_INACTIVE: '현재 판매하지 않는 옵션입니다.',
        SOLD_OUT: '품절된 상품입니다.',
        INSUFFICIENT_STOCK: `현재 재고는 ${item?.stockQuantity ?? 0}개입니다.`,
    };
    return messages[item?.unavailableReason] || '현재 구매할 수 없는 상품입니다.';
}

export function selectedCartTotal(items, selectedCartItemIds) {
    const selectedIds = new Set(selectedCartItemIds.map(String));
    return items.reduce((total, item) => {
        if (!isCartItemPurchasable(item) || !selectedIds.has(String(item.cartItemId))) return total;
        return total + Number(item.totalPrice || 0);
    }, 0);
}

export function selectedCartQuantity(items, selectedCartItemIds) {
    const selectedIds = new Set(selectedCartItemIds.map(String));
    return items.reduce((quantity, item) => {
        if (!isCartItemPurchasable(item) || !selectedIds.has(String(item.cartItemId)))
            return quantity;
        return quantity + Number(item.quantity || 0);
    }, 0);
}
