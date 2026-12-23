import test from 'node:test';
import assert from 'node:assert/strict';
import {
    createOrder,
    cancelOrder,
    getOrderCancellation,
    getOrder,
    getOrderByRequestId,
    getOrderDelivery,
    getOrders,
    getOrderStatus,
    previewOrder,
} from '../src/api/order.js';
import { setAccessToken } from '../src/api/token.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('order APIs use shared JWT and exact CART and DIRECT request DTOs', async () => {
    storage.clear();
    setAccessToken('order-token');
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        const status = calls.length === 2 ? 201 : 200;
        return new Response(JSON.stringify({ success: true, data: { orderNumber: 'TF-test' } }), {
            status,
        });
    };

    const cartPreview = { orderType: 'CART', cartItemIds: [94, 98] };
    const directOrder = {
        orderRequestId: 'a4a0d74c-0b8d-4a72-98f3-087b0686b584',
        orderType: 'DIRECT',
        items: [{ productOptionId: 256, quantity: 1 }],
        addressId: 3,
        deliveryRequest: null,
        expectedTotalAmount: 64800,
    };
    await previewOrder(cartPreview);
    await createOrder(directOrder);
    await getOrder('TF test/1');
    await getOrderStatus('TF test/1');
    await getOrderByRequestId('a4a0d74c-0b8d-4a72-98f3-087b0686b584');

    assert.deepEqual(
        calls.map(({ url, options }) => [url, options.method || 'GET']),
        [
            ['/api/orders/preview', 'POST'],
            ['/api/orders', 'POST'],
            ['/api/orders/TF%20test%2F1', 'GET'],
            ['/api/orders/TF%20test%2F1/status', 'GET'],
            ['/api/orders/requests/a4a0d74c-0b8d-4a72-98f3-087b0686b584', 'GET'],
        ],
    );
    assert.ok(calls.every(({ options }) => options.headers.Authorization === 'Bearer order-token'));
    assert.deepEqual(JSON.parse(calls[0].options.body), cartPreview);
    assert.deepEqual(JSON.parse(calls[1].options.body), directOrder);
});

test('order request lookup preserves backend errors and uses the shared authenticated client', async () => {
    setAccessToken('lookup-token');
    let call;
    globalThis.fetch = async (url, options) => {
        call = { url, options };
        return new Response(
            JSON.stringify({ success: false, error: { code: 'ORDER_NOT_FOUND', message: '없음' } }),
            { status: 404 },
        );
    };

    await assert.rejects(
        () => getOrderByRequestId('a4a0d74c-0b8d-4a72-98f3-087b0686b584'),
        (error) => error.status === 404 && error.code === 'ORDER_NOT_FOUND',
    );
    assert.equal(call.url, '/api/orders/requests/a4a0d74c-0b8d-4a72-98f3-087b0686b584');
    assert.equal(call.options.headers.Authorization, 'Bearer lookup-token');
});

test('201 creation and 200 idempotent response both return the common response data', async () => {
    let status = 201;
    globalThis.fetch = async () =>
        new Response(JSON.stringify({ success: true, data: { orderNumber: 'TF-same' } }), {
            status,
        });

    assert.deepEqual(await createOrder({}), { orderNumber: 'TF-same' });
    status = 200;
    assert.deepEqual(await createOrder({}), { orderNumber: 'TF-same' });
});

test('order API preserves backend error code and status', async () => {
    globalThis.fetch = async () =>
        new Response(
            JSON.stringify({
                success: false,
                error: { code: 'ORDER_TOTAL_CHANGED', message: '금액이 변경되었습니다.' },
            }),
            { status: 409 },
        );

    await assert.rejects(
        () => createOrder({}),
        (error) => error.status === 409 && error.code === 'ORDER_TOTAL_CHANGED',
    );
});

test('order history filters are encoded and delivery details use member API routes', async () => {
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        return new Response(JSON.stringify({ success: true, data: { items: [] } }), {
            status: 200,
        });
    };
    await getOrders({ page: 2, size: 10, status: 'PAID', startDate: '2026-12-01', endDate: '' });
    await getOrderDelivery('TF-order/1');

    assert.equal(calls[0].url, '/api/orders?page=2&size=10&status=PAID&startDate=2026-12-01');
    assert.equal(calls[1].url, '/api/orders/TF-order%2F1/delivery');
    assert.ok(calls.every(({ options }) => options.headers.Authorization));
});

test('order cancellation accepts 200 and 202, and status lookup is authenticated', async () => {
    setAccessToken('cancel-token');
    const calls = [];
    globalThis.fetch = async (url, options) => {
        calls.push({ url, options });
        const status = calls.length === 1 ? 202 : 200;
        return new Response(
            JSON.stringify({
                success: true,
                data: { orderStatus: 'CANCEL_PENDING', cancellationStatus: 'UNKNOWN' },
            }),
            { status },
        );
    };
    const request = {
        cancellationRequestId: 'a4a0d74c-0b8d-4a72-98f3-087b0686b584',
        cancelReason: '단순 변심',
    };

    const submitted = await cancelOrder('TF-order/1', request);
    const current = await getOrderCancellation('TF-order/1');

    assert.equal(submitted.status, 202);
    assert.equal(submitted.data.cancellationStatus, 'UNKNOWN');
    assert.equal(current.orderStatus, 'CANCEL_PENDING');
    assert.deepEqual(
        calls.map(({ url, options }) => [url, options.method || 'GET']),
        [
            ['/api/orders/TF-order%2F1/cancel', 'POST'],
            ['/api/orders/TF-order%2F1/cancellation', 'GET'],
        ],
    );
    assert.equal(calls[0].options.headers.Authorization, 'Bearer cancel-token');
    assert.deepEqual(JSON.parse(calls[0].options.body), request);
});
