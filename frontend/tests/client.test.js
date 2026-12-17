import test from 'node:test';
import assert from 'node:assert/strict';

import { request, ApiError } from '../src/api/client.js';

import { getAccessToken, setAccessToken } from '../src/api/token.js';

const storage = new Map();

globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('공통 성공 응답에서 data 추출', async () => {
    storage.clear();

    globalThis.fetch = async () =>
        new Response(
            JSON.stringify({
                success: true,
                data: { memberId: 1 },
            }),
            { status: 200 },
        );

    const result = await request('/members/me');

    assert.deepEqual(result, { memberId: 1 });
});

test('JWT Authorization 헤더 자동 추가', async () => {
    storage.clear();

    setAccessToken('test-token');

    globalThis.fetch = async (url, options) => {
        assert.equal(options.headers.Authorization, 'Bearer test-token');

        return new Response(
            JSON.stringify({
                success: true,
            }),
            { status: 200 },
        );
    };

    await request('/members/me');
});

test('비인증 요청에는 JWT 헤더 미포함', async () => {
    storage.clear();

    setAccessToken('test-token');

    globalThis.fetch = async (url, options) => {
        assert.equal(options.headers.Authorization, undefined);

        return new Response(
            JSON.stringify({
                success: true,
            }),
            { status: 200 },
        );
    };

    await request('/auth/login', {
        method: 'POST',
        auth: false,
        body: {
            email: 'test@example.com',
            password: 'Test1234!',
        },
    });
});

test('401 응답 시 기존 토큰 삭제', async () => {
    storage.clear();

    setAccessToken('expired-token');

    globalThis.fetch = async () =>
        new Response(
            JSON.stringify({
                success: false,
                error: {
                    code: 'UNAUTHORIZED',
                    message: '로그인이 필요합니다.',
                },
            }),
            { status: 401 },
        );

    await assert.rejects(
        () => request('/members/me'),
        (error) =>
            error instanceof ApiError && error.status === 401 && error.code === 'UNAUTHORIZED',
    );

    assert.equal(getAccessToken(), null);
});

test('서버 연결 실패 처리', async () => {
    storage.clear();

    globalThis.fetch = async () => {
        throw new Error('Connection failed');
    };

    await assert.rejects(
        () => request('/products'),
        (error) => error instanceof ApiError && error.code === 'NETWORK_ERROR',
    );
});

test('Multipart 요청 시 Content-Type 자동 생성 위임', async () => {
    storage.clear();

    const form = new FormData();

    form.append('file', new Blob(['image']), 'test.jpg');

    globalThis.fetch = async (url, options) => {
        assert.equal(options.headers['Content-Type'], undefined);

        assert.equal(options.body, form);

        return new Response(
            JSON.stringify({
                success: true,
            }),
            { status: 201 },
        );
    };

    await request('/members/me/images', {
        method: 'POST',
        body: form,
    });
});

test('이미지 Blob 응답 처리', async () => {
    storage.clear();

    globalThis.fetch = async () =>
        new Response(new Blob(['image']), {
            status: 200,
        });

    const result = await request('/members/me/images/active/content', { responseType: 'blob' });

    assert.ok(result instanceof Blob);
});

test('AbortSignal 취소는 네트워크 오류로 바꾸지 않고 전달', async () => {
    storage.clear();
    const error = new DOMException('Aborted', 'AbortError');
    globalThis.fetch = async () => {
        throw error;
    };
    await assert.rejects(
        () => request('/virtual-fittings/1', { signal: new AbortController().signal }),
        (actual) => actual === error,
    );
});
