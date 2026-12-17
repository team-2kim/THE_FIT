import test from 'node:test';
import assert from 'node:assert/strict';
import {
    deleteVirtualFitting,
    getSavedVirtualFittings,
    saveVirtualFitting,
    unsaveVirtualFitting,
} from '../src/api/fitting-archive.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('저장과 저장 해제는 지정한 HTTP Method와 URL을 사용한다', async () => {
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        return new Response(
            JSON.stringify({ success: true, data: { fittingId: 501, isSaved: true } }),
        );
    };

    await saveVirtualFitting(501);
    await unsaveVirtualFitting(501);

    assert.equal(calls[0].url, '/api/virtual-fittings/501/save');
    assert.equal(calls[0].options.method, 'PUT');
    assert.equal(calls[1].url, '/api/virtual-fittings/501/save');
    assert.equal(calls[1].options.method, 'DELETE');
});

test('저장 목록은 page와 size, AbortSignal을 전달한다', async () => {
    let sent;
    const controller = new AbortController();
    globalThis.fetch = async (url, options) => {
        sent = { url, options };
        return new Response(
            JSON.stringify({
                success: true,
                data: { items: [], page: 2, size: 12, totalElements: 13, totalPages: 2 },
            }),
        );
    };

    const result = await getSavedVirtualFittings({
        page: 2,
        size: 12,
        signal: controller.signal,
    });

    assert.equal(sent.url, '/api/virtual-fittings/saved?page=2&size=12');
    assert.equal(sent.options.signal, controller.signal);
    assert.equal(result.totalPages, 2);
});

test('피팅 결과 삭제는 DELETE를 보내고 공통 성공 응답을 처리한다', async () => {
    let sent;
    globalThis.fetch = async (url, options) => {
        sent = { url, options };
        return new Response(JSON.stringify({ success: true }));
    };

    const result = await deleteVirtualFitting(501);

    assert.equal(sent.url, '/api/virtual-fittings/501');
    assert.equal(sent.options.method, 'DELETE');
    assert.equal(result, null);
});
