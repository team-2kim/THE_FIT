import test from 'node:test';
import assert from 'node:assert/strict';
import { recoverOrderRequest } from '../src/order-request-recovery.js';

test('order lookup retries a progressing request finitely and returns the existing order', async () => {
    const ids = [];
    let reads = 0;
    const result = await recoverOrderRequest(
        async (id) => {
            ids.push(id);
            reads += 1;
            if (reads < 3) throw { status: 404, code: 'ORDER_NOT_FOUND' };
            return { orderNumber: 'TF-existing', orderStatus: 'EXPIRED' };
        },
        'same-request-id',
        { delays: [0, 0, 0, 0], pause: async () => {} },
    );

    assert.equal(result.status, 'found');
    assert.equal(result.order.orderNumber, 'TF-existing');
    assert.equal(result.order.orderStatus, 'EXPIRED');
    assert.deepEqual(ids, Array(3).fill('same-request-id'));
});

test('a found order resolves recovery without resending its create request', async () => {
    let createCalls = 0;
    const recovery = await recoverOrderRequest(
        async () => ({ orderNumber: 'TF-recovered', orderStatus: 'PENDING_PAYMENT' }),
        'same-request-id',
        { delays: [0], pause: async () => {} },
    );

    if (recovery.status !== 'found') createCalls += 1;
    assert.equal(recovery.order.orderNumber, 'TF-recovered');
    assert.equal(createCalls, 0);
});

test('not found after the retry limit never submits or changes the request ID', async () => {
    let reads = 0;
    const result = await recoverOrderRequest(
        async (id) => {
            reads += 1;
            assert.equal(id, 'kept-request-id');
            throw { status: 404, code: 'ORDER_NOT_FOUND' };
        },
        'kept-request-id',
        { delays: [0, 0, 0], pause: async () => {} },
    );

    assert.equal(result.status, 'not-found');
    assert.equal(reads, 3);
});

test('network lookup failures are retried only to the configured finite limit', async () => {
    let reads = 0;
    const result = await recoverOrderRequest(
        async () => {
            reads += 1;
            throw { status: 0, code: 'NETWORK_ERROR' };
        },
        'request-id',
        { delays: [0, 0], pause: async () => {} },
    );

    assert.equal(result.status, 'unavailable');
    assert.equal(reads, 2);
});

test('authentication and validation errors stop recovery immediately', async () => {
    let reads = 0;
    const result = await recoverOrderRequest(
        async () => {
            reads += 1;
            throw { status: 401, code: 'UNAUTHORIZED' };
        },
        'request-id',
        { delays: [0, 0, 0], pause: async () => {} },
    );

    assert.equal(result.status, 'error');
    assert.equal(result.error.status, 401);
    assert.equal(reads, 1);
});
