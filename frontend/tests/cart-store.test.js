import test from 'node:test';
import assert from 'node:assert/strict';
import { createPinia, setActivePinia } from 'pinia';

import { setAccessToken, getAccessToken } from '../src/api/token.js';
import { useShop } from '../src/store.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

function createShop() {
    setActivePinia(createPinia());
    return useShop();
}

function cartResponse(totalQuantity = 2) {
    return {
        success: true,
        data: {
            items: [
                {
                    cartItemId: 8,
                    productOptionId: 256,
                    quantity: totalQuantity,
                    purchasable: true,
                    totalPrice: 78000,
                },
            ],
            itemCount: 1,
            totalQuantity,
            totalPrice: 78000,
        },
    };
}

test('cart state loads with the existing JWT and is held in memory', async () => {
    storage.clear();
    const shop = createShop();
    shop.member = { memberId: 7 };
    setAccessToken('member-token');
    let requestOptions;
    globalThis.fetch = async (_url, options) => {
        requestOptions = options;
        return new Response(JSON.stringify(cartResponse()), { status: 200 });
    };

    await shop.loadCart();

    assert.equal(requestOptions.headers.Authorization, 'Bearer member-token');
    assert.equal(shop.cartOwnerId, 7);
    assert.equal(shop.cart.totalQuantity, 2);
    assert.equal(shop.cartLoaded, true);
});

test('cart state is cleared on logout and a late response cannot cross member accounts', async () => {
    storage.clear();
    const shop = createShop();
    shop.member = { memberId: 7 };
    let resolveResponse;
    globalThis.fetch = () =>
        new Promise((resolve) => {
            resolveResponse = resolve;
        });

    const pending = shop.loadCart();
    shop.member = { memberId: 9 };
    shop.resetCart();
    resolveResponse(new Response(JSON.stringify(cartResponse(5)), { status: 200 }));
    await pending;

    assert.deepEqual(shop.cart, { items: [], itemCount: 0, totalQuantity: 0, totalPrice: 0 });
    assert.equal(shop.cartOwnerId, null);

    setAccessToken('member-token');
    shop.cart = cartResponse().data;
    shop.clear();
    assert.equal(shop.member, null);
    assert.equal(getAccessToken(), null);
    assert.equal(shop.cart.totalQuantity, 0);
});

test('cart lookup without a member does not issue an authenticated request', async () => {
    const shop = createShop();
    let calls = 0;
    globalThis.fetch = async () => {
        calls += 1;
        return new Response(JSON.stringify(cartResponse()), { status: 200 });
    };

    await shop.loadCart();

    assert.equal(calls, 0);
    assert.equal(shop.cartLoaded, false);
});

test('batch add posts once, refreshes the server cart, and updates the badge total', async () => {
    storage.clear();
    const shop = createShop();
    shop.member = { memberId: 7 };
    setAccessToken('member-token');
    const requests = [];
    globalThis.fetch = async (url, options) => {
        requests.push({ url, options });
        if (url.endsWith('/batch')) {
            return new Response(JSON.stringify({ success: true, data: { itemCount: 2 } }), {
                status: 201,
            });
        }
        return new Response(
            JSON.stringify({
                success: true,
                data: {
                    items: [],
                    itemCount: 2,
                    totalQuantity: 4,
                    totalPrice: 120000,
                },
            }),
            { status: 200 },
        );
    };

    const result = await shop.addCartItemsBatch([
        { productOptionId: 256, quantity: 1 },
        { productOptionId: 264, quantity: 1 },
    ]);

    assert.equal(requests.filter(({ options }) => options.method === 'POST').length, 1);
    assert.equal(requests.length, 2);
    assert.equal(result.cartSynced, true);
    assert.equal(shop.cart.totalQuantity, 4);
    assert.equal(shop.cart.totalPrice, 120000);
});
