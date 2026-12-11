import test from 'node:test';
import assert from 'node:assert/strict';

import {
    getAccessToken,
    setAccessToken,
    clearAccessToken
} from '../src/api/token.js';

const storage = new Map();

globalThis.sessionStorage = {
    getItem: key => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: key => storage.delete(key)
};

test('Access Token 저장 및 조회', () => {

    storage.clear();

    setAccessToken('test-access-token');

    assert.equal(
        getAccessToken(),
        'test-access-token'
    );
});

test('Access Token 삭제', () => {

    storage.clear();

    setAccessToken('test-access-token');

    clearAccessToken();

    assert.equal(getAccessToken(), null);
});

test('빈 Access Token 저장 거부', () => {

    assert.throws(
        () => setAccessToken(''),
        /유효하지 않은 인증 토큰/
    );
});