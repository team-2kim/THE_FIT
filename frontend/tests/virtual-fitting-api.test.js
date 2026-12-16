import test from 'node:test';
import assert from 'node:assert/strict';
import {
    createVirtualFitting,
    getVirtualFitting,
    getVirtualFittingOriginalImage,
} from '../src/api/virtual-fitting.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('생성 API는 상품 ID만 JSON으로 전달한다', async () => {
    let sent;
    globalThis.fetch = async (url, options) => {
        sent = { url, options };
        return new Response(
            JSON.stringify({ success: true, data: { fittingId: 501, status: 'PENDING' } }),
            { status: 202 },
        );
    };
    const result = await createVirtualFitting([101, 205]);
    assert.equal(sent.url, '/api/virtual-fittings');
    assert.deepEqual(JSON.parse(sent.options.body), { productIds: [101, 205] });
    assert.deepEqual(result, { fittingId: 501, status: 'PENDING' });
});

test('상태 조회에 AbortSignal을 전달하고 본문 사진은 인증 Blob으로 받는다', async () => {
    const controller = new AbortController();
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        return new Response(JSON.stringify({ success: true, data: { status: 'PROCESSING' } }));
    };
    await getVirtualFitting(501, { signal: controller.signal });
    assert.equal(calls[0].url, '/api/virtual-fittings/501');
    assert.equal(calls[0].options.signal, controller.signal);

    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        return new Response(new Blob(['photo'], { type: 'image/jpeg' }));
    };
    const image = await getVirtualFittingOriginalImage(32, { signal: controller.signal });
    assert.equal(calls[1].url, '/api/members/me/images/active/content?imageId=32');
    assert.equal(calls[1].options.signal, controller.signal);
    assert.equal(await image.text(), 'photo');
});
