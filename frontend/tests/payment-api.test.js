import test from 'node:test';
import assert from 'node:assert/strict';
import {
    confirmPayment,
    exchangePaymentQr,
    getMobilePayment,
    getMobilePaymentStatus,
    issuePaymentQr,
    preparePayment,
} from '../src/api/payment.js';
import { getAccessToken, setAccessToken } from '../src/api/token.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('PC QR and prepare requests use the existing member JWT', async () => {
    storage.clear();
    setAccessToken('pc-member-token');
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        return new Response(JSON.stringify({ success: true, data: { orderNumber: 'TF-test' } }), {
            status: 200,
        });
    };

    await issuePaymentQr('TF-test');
    await preparePayment('TF-test');
    assert.deepEqual(
        calls.map(({ url }) => url),
        ['/api/payments/qr', '/api/payments/prepare'],
    );
    assert.ok(
        calls.every(({ options }) => options.headers.Authorization === 'Bearer pc-member-token'),
    );
    assert.deepEqual(JSON.parse(calls[0].options.body), { orderNumber: 'TF-test' });
    assert.deepEqual(JSON.parse(calls[1].options.body), { orderNumber: 'TF-test' });
});

test('PC direct payment prepares by order number without issuing or exchanging a QR', async () => {
    storage.clear();
    setAccessToken('pc-direct-token');
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        return new Response(JSON.stringify({ success: true, data: { orderId: 'TFPG-server' } }), {
            status: 200,
        });
    };

    await preparePayment('TF-direct');

    assert.equal(calls.length, 1);
    assert.equal(calls[0].url, '/api/payments/prepare');
    assert.equal(calls[0].options.headers.Authorization, 'Bearer pc-direct-token');
    assert.equal(calls[0].options.credentials, 'omit');
    assert.deepEqual(JSON.parse(calls[0].options.body), { orderNumber: 'TF-direct' });
});

test('mobile exchange, detail, status and confirm include cookies and never attach a stored JWT', async () => {
    storage.clear();
    setAccessToken('other-member-token');
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        return new Response(JSON.stringify({ success: true, data: { orderNumber: 'TF-test' } }), {
            status: 200,
        });
    };

    await exchangePaymentQr('a'.repeat(43));
    await getMobilePayment();
    await getMobilePaymentStatus();
    await preparePayment(undefined, { mobileSession: true });
    assert.equal(
        (
            await confirmPayment(
                {
                    paymentKey: 'pay-key-123',
                    orderId: 'TFPG_12345678901234567890123456789012',
                    amount: 1000,
                },
                { mobileSession: true },
            )
        ).status,
        200,
    );

    assert.deepEqual(
        calls.map(({ url }) => url),
        [
            '/api/payments/qr/exchange',
            '/api/payments/mobile',
            '/api/payments/mobile/status',
            '/api/payments/prepare',
            '/api/payments/confirm',
        ],
    );
    assert.ok(calls.every(({ options }) => options.credentials === 'include'));
    assert.ok(calls.every(({ options }) => options.headers.Authorization === undefined));
    assert.deepEqual(JSON.parse(calls[0].options.body), { token: 'a'.repeat(43) });
    assert.equal(JSON.parse(calls[3].options.body || 'null'), null);
});

test('PC confirm uses JWT and exposes HTTP 202 as an unresolved result', async () => {
    storage.clear();
    setAccessToken('member-token');
    globalThis.fetch = async () =>
        new Response(
            JSON.stringify({
                success: true,
                data: { orderStatus: 'PAYMENT_PROCESSING', paymentStatus: 'UNKNOWN' },
            }),
            { status: 202 },
        );

    const response = await confirmPayment({
        paymentKey: 'pay-key-123',
        orderId: 'TFPG_12345678901234567890123456789012',
        amount: 1000,
    });
    assert.equal(response.status, 202);
    assert.equal(response.data.orderStatus, 'PAYMENT_PROCESSING');
    assert.equal(globalThis.sessionStorage.getItem('the-fit-access-token'), 'member-token');
    assert.equal(getAccessToken(), 'member-token');
});

test('PC confirm keeps JWT authentication when a mobile cookie may also exist', async () => {
    storage.clear();
    setAccessToken('pc-confirm-token');
    let options;
    globalThis.fetch = async (_url, requestOptions) => {
        options = requestOptions;
        return new Response(JSON.stringify({ success: true, data: { orderStatus: 'PAID' } }), {
            status: 200,
        });
    };

    await confirmPayment({ paymentKey: 'pay-key-123', orderId: 'TFPG_order-123', amount: 1000 });
    assert.equal(options.headers.Authorization, 'Bearer pc-confirm-token');
    assert.equal(options.credentials, 'omit');
});

test('mobile confirm explicitly omits JWT even when a different member token is stored', async () => {
    storage.clear();
    setAccessToken('other-member-token');
    let options;
    globalThis.fetch = async (_url, requestOptions) => {
        options = requestOptions;
        return new Response(JSON.stringify({ success: true, data: { orderStatus: 'PAID' } }), {
            status: 200,
        });
    };

    await confirmPayment(
        { paymentKey: 'pay-key-123', orderId: 'TFPG_order-123', amount: 1000 },
        { mobileSession: true },
    );
    assert.equal(options.headers.Authorization, undefined);
    assert.equal(options.credentials, 'include');
    assert.equal(getAccessToken(), 'other-member-token');
});

test('mobile session 401 does not clear or act on a separate stored member JWT', async () => {
    storage.clear();
    setAccessToken('member-token-stays');
    globalThis.fetch = async () =>
        new Response(
            JSON.stringify({
                success: false,
                error: { code: 'PAYMENT_SESSION_INVALID', message: '세션 만료' },
            }),
            { status: 401 },
        );

    await assert.rejects(
        () => getMobilePayment(),
        (error) => error.status === 401 && error.code === 'PAYMENT_SESSION_INVALID',
    );
    assert.equal(getAccessToken(), 'member-token-stays');
});
