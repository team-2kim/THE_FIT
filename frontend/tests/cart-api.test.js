import test from 'node:test';
import assert from 'node:assert/strict';

import {
    addCartItem,
    addCartItemsBatch,
    clearCart,
    deleteCartItem,
    getCartItems,
    updateCartItem,
} from '../src/api/cart.js';
import { setAccessToken } from '../src/api/token.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('cart API uses /api path, shared bearer token, and request methods/bodies', async () => {
    storage.clear();
    setAccessToken('cart-token');
    const requests = [];
    globalThis.fetch = async (url, options) => {
        requests.push({ url, options });
        return new Response(JSON.stringify({ success: true, data: { items: [] } }), {
            status: 200,
        });
    };

    await getCartItems();
    await addCartItem(256, 1);
    await updateCartItem(9, 3);
    await deleteCartItem(9);
    await clearCart();

    assert.deepEqual(
        requests.map(({ url, options }) => [url, options.method || 'GET']),
        [
            ['/api/cart/items', 'GET'],
            ['/api/cart/items', 'POST'],
            ['/api/cart/items/9', 'PATCH'],
            ['/api/cart/items/9', 'DELETE'],
            ['/api/cart/items', 'DELETE'],
        ],
    );
    assert.ok(
        requests.every(({ options }) => options.headers.Authorization === 'Bearer cart-token'),
    );
    assert.deepEqual(JSON.parse(requests[1].options.body), { productOptionId: 256, quantity: 1 });
    assert.deepEqual(JSON.parse(requests[2].options.body), { quantity: 3 });
});

test('successful delete response without data is accepted', async () => {
    globalThis.fetch = async () => new Response(JSON.stringify({ success: true }), { status: 200 });

    assert.equal(await deleteCartItem(2), null);
    assert.equal(await clearCart(), null);
});

test('outfit batch cart add posts all product options in one authenticated request', async () => {
    storage.clear();
    setAccessToken('batch-cart-token');
    const requests = [];
    globalThis.fetch = async (url, options) => {
        requests.push({ url, options });
        return new Response(
            JSON.stringify({ success: true, data: { itemCount: 2, requestedQuantity: 2 } }),
            { status: 201 },
        );
    };
    const items = [
        { productOptionId: 256, quantity: 1 },
        { productOptionId: 264, quantity: 1 },
    ];

    const result = await addCartItemsBatch(items);

    assert.equal(requests.length, 1);
    assert.equal(requests[0].url, '/api/cart/items/batch');
    assert.equal(requests[0].options.method, 'POST');
    assert.equal(requests[0].options.headers.Authorization, 'Bearer batch-cart-token');
    assert.deepEqual(JSON.parse(requests[0].options.body), { items });
    assert.deepEqual(result, { itemCount: 2, requestedQuantity: 2 });
});

test('cart API preserves backend error codes for stock and authentication handling', async () => {
    globalThis.fetch = async () =>
        new Response(
            JSON.stringify({
                success: false,
                error: { code: 'INSUFFICIENT_STOCK', message: '현재 재고보다 많습니다.' },
            }),
            { status: 409 },
        );

    await assert.rejects(
        () => addCartItem(256, 4),
        (error) => error.status === 409 && error.code === 'INSUFFICIENT_STOCK',
    );
});
