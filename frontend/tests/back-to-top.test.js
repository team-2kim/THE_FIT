import test from 'node:test';
import assert from 'node:assert/strict';
import { shouldShowBackToTop } from '../src/back-to-top.js';

test('맨 위로 이동 버튼은 지정된 스크롤 기준부터 보인다', () => {
    assert.equal(shouldShowBackToTop(0), false);
    assert.equal(shouldShowBackToTop(399), false);
    assert.equal(shouldShowBackToTop(400), true);
    assert.equal(shouldShowBackToTop(14781.5), true);
});

test('유효하지 않은 스크롤 값은 버튼을 숨긴다', () => {
    assert.equal(shouldShowBackToTop(Number.NaN), false);
    assert.equal(shouldShowBackToTop(Number.POSITIVE_INFINITY), false);
});
