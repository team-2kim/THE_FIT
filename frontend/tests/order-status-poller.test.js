import test from 'node:test';
import assert from 'node:assert/strict';
import { createOrderStatusPoller } from '../src/order-status-poller.js';

function fakeTimers() {
    let nextId = 0;
    const callbacks = new Map();
    return {
        callbacks,
        setTimeoutFn(callback, delay) {
            const id = ++nextId;
            callbacks.set(id, { callback, delay });
            return id;
        },
        clearTimeoutFn(id) {
            callbacks.delete(id);
        },
    };
}

test('status polling is single-flight and stops after a terminal server status', async () => {
    const timers = fakeTimers();
    const documentRef = { hidden: false };
    let calls = 0;
    let resolveStatus;
    let latest;
    const poller = createOrderStatusPoller({
        fetchStatus: () => {
            calls += 1;
            return new Promise((resolve) => {
                resolveStatus = resolve;
            });
        },
        onStatus: (status) => (latest = status),
        onError: () => {},
        documentRef,
        setTimeoutFn: timers.setTimeoutFn,
        clearTimeoutFn: timers.clearTimeoutFn,
    });

    poller.start();
    const first = poller.checkNow();
    assert.equal(calls, 1);
    const concurrent = poller.checkNow();
    assert.equal(calls, 1);
    resolveStatus({ orderStatus: 'EXPIRED' });
    await Promise.all([first, concurrent]);
    await Promise.resolve();

    assert.equal(latest.orderStatus, 'EXPIRED');
    assert.equal(timers.callbacks.size, 0);
});

test('hidden tabs skip polling and visibility return runs one immediate status check', async () => {
    const timers = fakeTimers();
    const documentRef = { hidden: true };
    let calls = 0;
    const poller = createOrderStatusPoller({
        fetchStatus: async () => {
            calls += 1;
            return { orderStatus: 'PENDING_PAYMENT' };
        },
        onStatus: () => {},
        onError: () => {},
        documentRef,
        setTimeoutFn: timers.setTimeoutFn,
        clearTimeoutFn: timers.clearTimeoutFn,
    });

    poller.start();
    assert.equal(calls, 0);
    documentRef.hidden = false;
    poller.onVisibilityChange();
    await new Promise((resolve) => setImmediate(resolve));
    assert.equal(calls, 1);
    assert.equal(timers.callbacks.size, 1);
    poller.stop();
    assert.equal(timers.callbacks.size, 0);
});

test('poll errors back off and stop clears the scheduled retry', async () => {
    const timers = fakeTimers();
    let delay;
    let errors = 0;
    const poller = createOrderStatusPoller({
        fetchStatus: async () => {
            throw new Error('temporary');
        },
        onStatus: () => {},
        onError: () => (errors += 1),
        intervalMs: 5000,
        documentRef: { hidden: false },
        setTimeoutFn: (callback, value) => {
            delay = value;
            return timers.setTimeoutFn(callback, value);
        },
        clearTimeoutFn: timers.clearTimeoutFn,
    });

    poller.start();
    await new Promise((resolve) => setImmediate(resolve));
    assert.equal(errors, 1);
    assert.equal(delay, 10000);
    poller.stop();
    assert.equal(timers.callbacks.size, 0);
});
