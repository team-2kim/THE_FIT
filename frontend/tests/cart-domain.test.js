import test from 'node:test';
import assert from 'node:assert/strict';

import {
    cartUnavailableMessage,
    createCartItemRequest,
    isCartItemPurchasable,
    selectedCartQuantity,
    selectedCartTotal,
} from '../src/api/cart-domain.js';

test('detail cart request uses the selected product option ID and default quantity', () => {
    assert.deepEqual(createCartItemRequest(256, true), { productOptionId: 256, quantity: 1 });
    assert.equal(createCartItemRequest(256, false), null);
    assert.equal(createCartItemRequest(null, true), null);
});

test('only server-marked purchasable cart items can be selected', () => {
    assert.equal(isCartItemPurchasable({ purchasable: true }), true);
    assert.equal(isCartItemPurchasable({ purchasable: false }), false);
    assert.equal(isCartItemPurchasable({}), false);
});

test('selected amount includes only selected purchasable cart item IDs', () => {
    const items = [
        { cartItemId: 1, purchasable: true, totalPrice: 129600 },
        { cartItemId: 2, purchasable: true, totalPrice: 39000 },
        { cartItemId: 3, purchasable: false, totalPrice: 50000 },
    ];

    assert.equal(selectedCartTotal(items, [1, '3']), 129600);
    assert.equal(selectedCartTotal(items, []), 0);
});

test('selected quantity excludes unavailable and unselected cart item IDs', () => {
    const items = [
        { cartItemId: 1, purchasable: true, quantity: 2 },
        { cartItemId: 2, purchasable: true, quantity: 3 },
        { cartItemId: 3, purchasable: false, quantity: 4 },
    ];

    assert.equal(selectedCartQuantity(items, ['2', 3]), 3);
});

test('unavailable cart reasons map to customer-facing Korean messages', () => {
    assert.equal(
        cartUnavailableMessage({ unavailableReason: 'PRODUCT_OFF_SALE' }),
        '판매가 중단된 상품입니다.',
    );
    assert.equal(
        cartUnavailableMessage({ unavailableReason: 'OPTION_INACTIVE' }),
        '현재 판매하지 않는 옵션입니다.',
    );
    assert.equal(cartUnavailableMessage({ unavailableReason: 'SOLD_OUT' }), '품절된 상품입니다.');
    assert.equal(
        cartUnavailableMessage({ unavailableReason: 'INSUFFICIENT_STOCK', stockQuantity: 2 }),
        '현재 재고는 2개입니다.',
    );
});
