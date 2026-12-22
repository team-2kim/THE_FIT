import test from 'node:test';
import assert from 'node:assert/strict';
import { webcrypto } from 'node:crypto';
import {
    CHECKOUT_DRAFT_KEY,
    beginCheckout,
    clearCheckoutDraft,
    createOrderPayload,
    createOrderRequestId,
    formatCountdown,
    formatSeoulDate,
    isOrderStatusPollingComplete,
    normalizeDeliveryRequest,
    normalizeOrderTarget,
    orderRequestFingerprint,
    readCheckoutDraft,
    remainingSeconds,
    writeCheckoutDraft,
} from '../src/api/order-domain.js';

function storageMock() {
    const values = new Map();
    return {
        values,
        getItem: (key) => values.get(key) ?? null,
        setItem: (key, value) => values.set(key, value),
        removeItem: (key) => values.delete(key),
    };
}

test('checkout target validation keeps only safe DIRECT and CART identifiers', () => {
    assert.deepEqual(
        normalizeOrderTarget({
            orderType: 'DIRECT',
            items: [{ productOptionId: '256', quantity: 1 }],
        }),
        {
            orderType: 'DIRECT',
            items: [{ productOptionId: 256, quantity: 1 }],
        },
    );
    assert.equal(normalizeOrderTarget({ orderType: 'CART', cartItemIds: [1, 1] }), null);
    assert.equal(
        normalizeOrderTarget({
            orderType: 'DIRECT',
            items: [{ productOptionId: -1, quantity: 1 }],
        }),
        null,
    );
});

test('checkout session restores only the owner target and an unresolved key, without PII', () => {
    const storage = storageMock();
    const target = { orderType: 'CART', cartItemIds: [94, 98] };
    const first = beginCheckout(7, target, storage);
    assert.equal(first.resumed, false);
    first.draft.attempt = {
        orderRequestId: 'request-id',
        addressId: 3,
        requestFingerprint: 'digest-only',
    };
    writeCheckoutDraft(first.draft, storage);

    const restored = readCheckoutDraft(7, storage);
    assert.equal(restored.attempt.orderRequestId, 'request-id');
    assert.equal(
        beginCheckout(
            7,
            { orderType: 'DIRECT', items: [{ productOptionId: 256, quantity: 1 }] },
            storage,
        ).resumed,
        true,
    );
    assert.equal(readCheckoutDraft(8, storage), null);
    assert.equal(storage.getItem(CHECKOUT_DRAFT_KEY), null);
});

test('checkout draft keeps only identifiers and a digest, not prices or delivery text', async () => {
    const storage = storageMock();
    const target = { orderType: 'DIRECT', items: [{ productOptionId: 256, quantity: 1 }] };
    const payload = createOrderPayload({
        draft: target,
        orderRequestId: 'request-id',
        addressId: 3,
        deliveryRequest: '문 앞에 놓아주세요',
        expectedTotalAmount: 64800,
    });
    const requestFingerprint = await orderRequestFingerprint(payload, webcrypto);
    writeCheckoutDraft(
        {
            memberId: 7,
            ...target,
            attempt: { orderRequestId: 'request-id', addressId: 3, requestFingerprint },
        },
        storage,
    );

    const serialized = storage.getItem(CHECKOUT_DRAFT_KEY);
    assert.equal(serialized.includes('64800'), false);
    assert.equal(serialized.includes('문 앞에 놓아주세요'), false);
    assert.equal(serialized.includes('expectedTotalAmount'), false);
    assert.equal(serialized.includes(requestFingerprint), true);
});

test('order retry fingerprint is stable but changes with address, delivery request, or expected amount', async () => {
    const draft = { orderType: 'DIRECT', items: [{ productOptionId: 256, quantity: 1 }] };
    const base = createOrderPayload({
        draft,
        orderRequestId: createOrderRequestId(webcrypto),
        addressId: 3,
        deliveryRequest: '문 앞에 놓아주세요',
        expectedTotalAmount: 64800,
    });
    const fingerprint = await orderRequestFingerprint(base, webcrypto);
    assert.equal(await orderRequestFingerprint({ ...base }, webcrypto), fingerprint);
    assert.notEqual(
        await orderRequestFingerprint({ ...base, addressId: 4 }, webcrypto),
        fingerprint,
    );
    assert.notEqual(
        await orderRequestFingerprint({ ...base, deliveryRequest: null }, webcrypto),
        fingerprint,
    );
    assert.notEqual(
        await orderRequestFingerprint({ ...base, expectedTotalAmount: 65000 }, webcrypto),
        fingerprint,
    );
    assert.equal(normalizeDeliveryRequest('   '), null);
});

test('order request ID uses UUID format and current countdown uses the UTC instant directly', () => {
    assert.match(
        createOrderRequestId(webcrypto),
        /^[\da-f]{8}-[\da-f]{4}-4[\da-f]{3}-[89ab][\da-f]{3}-[\da-f]{12}$/i,
    );
    assert.equal(remainingSeconds('2026-12-22T05:45:02Z', Date.parse('2026-12-22T05:35:02Z')), 600);
    assert.equal(formatCountdown(599), '09:59');
    assert.equal(formatCountdown(-1), '00:00');
    assert.match(formatSeoulDate('2026-12-22T05:35:02Z'), /2026.*오후 02:35/);
});

test('polling stops after server-confirmed terminal states only', () => {
    assert.equal(isOrderStatusPollingComplete('PENDING_PAYMENT'), false);
    assert.equal(isOrderStatusPollingComplete('PAYMENT_PROCESSING'), false);
    assert.equal(isOrderStatusPollingComplete('EXPIRED'), true);
    assert.equal(isOrderStatusPollingComplete('PAID'), true);
});

test('clearing checkout state removes the session-only draft', () => {
    const storage = storageMock();
    writeCheckoutDraft({ memberId: 7, orderType: 'CART', cartItemIds: [1] }, storage);
    clearCheckoutDraft(storage);
    assert.equal(storage.getItem(CHECKOUT_DRAFT_KEY), null);
});
