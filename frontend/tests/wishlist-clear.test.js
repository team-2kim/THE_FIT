import test from 'node:test';
import assert from 'node:assert/strict';

import { createPinia, setActivePinia } from 'pinia';
import { api } from '../src/api/index.js';
import { setAccessToken } from '../src/api/token.js';
import { useShop } from '../src/store.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('찜 전체 해제는 인증 JWT로 DELETE 한 번만 요청한다', async () => {
    storage.clear();
    setAccessToken('wishlist-member-token');
    const requests = [];
    globalThis.fetch = async (url, options) => {
        requests.push({ url, options });
        return new Response(JSON.stringify({ success: true }), { status: 200 });
    };

    await api.clearWishlist();

    assert.equal(requests.length, 1);
    assert.equal(requests[0].url, '/api/wishlists');
    assert.equal(requests[0].options.method, 'DELETE');
    assert.equal(requests[0].options.headers.Authorization, 'Bearer wishlist-member-token');
});

test('찜 전체 해제 성공은 store 상품을 한 번에 비운다', async () => {
    setActivePinia(createPinia());
    setAccessToken('wishlist-store-token');
    const shop = useShop();
    shop.member = { memberId: 71 };
    shop.wishlist = [{ productId: 1 }, { productId: 2 }];
    globalThis.fetch = async () => new Response(JSON.stringify({ success: true }), { status: 200 });

    await shop.clearWishlist();

    assert.deepEqual(shop.wishlist, []);
});

test('DELETE 응답 유실 시 회원 찜 목록을 다시 조회하고 결과를 확인한다', async () => {
    setActivePinia(createPinia());
    setAccessToken('wishlist-recovery-token');
    const shop = useShop();
    shop.member = { memberId: 72 };
    shop.wishlist = [{ productId: 3 }];
    const requests = [];
    globalThis.fetch = async (url, options) => {
        requests.push({ url, method: options.method || 'GET' });
        if (options.method === 'DELETE') throw new TypeError('response lost');
        return new Response(JSON.stringify({ success: true, data: [] }), { status: 200 });
    };

    const result = await shop.clearWishlist();

    assert.deepEqual(requests, [
        { url: '/api/wishlists', method: 'DELETE' },
        { url: '/api/wishlists', method: 'GET' },
    ]);
    assert.equal(result.recovered, true);
    assert.deepEqual(shop.wishlist, []);
});

test('찜 전체 해제 UI는 공통 확인 모달을 사용하고 검색 중에도 전체 범위를 알린다', async () => {
    const { readFile } = await import('node:fs/promises');
    const source = await readFile(new URL('../src/views/Wishlist.vue', import.meta.url), 'utf8');
    assert.match(source, /<ActionModal/);
    assert.match(source, /현재 검색 결과만이 아니라 찜한 상품 전체/);
    assert.doesNotMatch(source, /\bconfirm\s*\(/);
    assert.match(source, /찜한 상품을 모두 해제했어요\./);
});
