import test from 'node:test';
import assert from 'node:assert/strict';

import {
    createAddress,
    deleteAddress,
    getAddress,
    getAddresses,
    setDefaultAddress,
    updateAddress,
} from '../src/api/address.js';
import { setAccessToken } from '../src/api/token.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('address API uses member JWT and all six endpoint methods', async () => {
    storage.clear();
    setAccessToken('address-token');
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        return new Response(JSON.stringify({ success: true, data: { addressId: 1 } }), {
            status: options.method === 'POST' ? 201 : 200,
        });
    };
    const data = { addressName: '집', postalCode: '01234' };

    await getAddresses();
    await getAddress(1);
    await createAddress(data);
    await updateAddress(1, { addressDetail: null });
    await setDefaultAddress(1);
    await deleteAddress(1);

    assert.deepEqual(
        calls.map(({ url, options }) => [url, options.method || 'GET']),
        [
            ['/api/addresses', 'GET'],
            ['/api/addresses/1', 'GET'],
            ['/api/addresses', 'POST'],
            ['/api/addresses/1', 'PATCH'],
            ['/api/addresses/1/default', 'PATCH'],
            ['/api/addresses/1', 'DELETE'],
        ],
    );
    assert.ok(
        calls.every(({ options }) => options.headers.Authorization === 'Bearer address-token'),
    );
    assert.deepEqual(JSON.parse(calls[2].options.body), data);
    assert.deepEqual(JSON.parse(calls[3].options.body), { addressDetail: null });
    assert.equal(calls[4].options.body, undefined);
});

test('address API preserves backend validation and ownership errors', async () => {
    globalThis.fetch = async () =>
        new Response(
            JSON.stringify({
                success: false,
                error: { code: 'ADDRESS_NOT_FOUND', message: '배송지를 찾을 수 없습니다.' },
            }),
            { status: 404 },
        );

    await assert.rejects(
        () => getAddress(99),
        (error) => error.status === 404 && error.code === 'ADDRESS_NOT_FOUND',
    );
});
