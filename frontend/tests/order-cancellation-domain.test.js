import test from 'node:test';
import assert from 'node:assert/strict';
import {
    cancellationCanRetry,
    cancellationReasonMessage,
    cancellationStatusLabel,
} from '../src/api/order-cancellation-domain.js';

test('cancellation guidance distinguishes unpaid and paid orders', () => {
    assert.match(
        cancellationReasonMessage({ orderStatus: 'PENDING_PAYMENT' }),
        /별도 환불은 발생하지 않습니다/,
    );
    assert.match(cancellationReasonMessage({ orderStatus: 'PAID' }), /전액의 취소를 요청합니다/);
});

test('cancellation status copy and retry only allow confirmed failures', () => {
    assert.equal(cancellationStatusLabel('UNKNOWN'), '취소 결과 확인 중');
    assert.equal(cancellationCanRetry('FAILED'), true);
    assert.equal(cancellationCanRetry('UNKNOWN'), false);
});
