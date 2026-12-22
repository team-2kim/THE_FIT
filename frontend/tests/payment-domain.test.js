import test from 'node:test';
import assert from 'node:assert/strict';
import {
    buildTossPaymentParams,
    canStartDirectPayment,
    cachePaymentQr,
    cleanPaymentRedirectUrl,
    clearCachedPaymentQr,
    confirmTossCallbackOnce,
    getCachedPaymentQr,
    hasConfirmedMobilePaymentSession,
    isConfirmedPaymentResponse,
    isUncertainPaymentResponse,
    maskRecipientPhone,
    markMobilePaymentSessionConfirmed,
    mobileShippingFee,
    mobilePaymentAmounts,
    parsePaymentContext,
    parseQrTokenHash,
    parseTossFailureCode,
    parseTossSuccessQuery,
    paymentFailureMessage,
    paymentItemImageUrl,
    paymentStatusMessage,
} from '../src/payment-domain.js';
import { formatWon } from '../src/api/order-domain.js';

test('QR token is extracted from the fragment and invalid or duplicated tokens are rejected', () => {
    const token = 'a'.repeat(43);
    assert.deepEqual(parseQrTokenHash(`#token=${token}`), { status: 'valid', token });
    assert.equal(parseQrTokenHash(`#token=${token}&token=${token}`).status, 'invalid');
    assert.equal(parseQrTokenHash('#token=bad').status, 'invalid');
    assert.equal(parseQrTokenHash('').status, 'missing');
});

test('redirect cleanup removes PG credentials while preserving safe order navigation context', () => {
    let replacement;
    const location = {
        pathname: '/pay/success',
        search: '?paymentKey=secret&orderNumber=TF-safe',
        state: { key: 'router' },
    };
    const history = {
        state: location.state,
        replaceState: (...args) => {
            replacement = args;
        },
    };
    cleanPaymentRedirectUrl(location, history, '/pay/success', {
        orderNumber: 'TF-safe',
        flow: 'mobile',
    });
    assert.equal(replacement[2], '/pay/success?orderNumber=TF-safe&flow=mobile');
    assert.equal(replacement[0], history.state);
    assert.equal(replacement[1], '');
});

test('Toss success query validates required singleton parameters and numeric amount', () => {
    assert.deepEqual(
        parseTossSuccessQuery(
            '?paymentKey=pay-key-123&orderId=TFPG_12345678901234567890123456789012&amount=198240',
        ),
        {
            valid: true,
            paymentKey: 'pay-key-123',
            orderId: 'TFPG_12345678901234567890123456789012',
            amount: 198240,
        },
    );
    assert.equal(
        parseTossSuccessQuery('?paymentKey=x&paymentKey=y&orderId=TFPG_123456&amount=1').valid,
        false,
    );
    assert.equal(
        parseTossSuccessQuery('?paymentKey=x&orderId=TFPG_123456&amount=1.2').valid,
        false,
    );
    assert.equal(parseTossSuccessQuery('?paymentKey=x&orderId=TFPG_123456&amount=-1').valid, false);
});

test('Toss fail URL reads only a safe code and does not expose its message', () => {
    assert.equal(
        parseTossFailureCode('?code=USER_CANCEL&message=%3Cb%3Efailed%3C%2Fb%3E'),
        'USER_CANCEL',
    );
    assert.equal(parseTossFailureCode('?code=USER_CANCEL&code=INVALID_CARD'), null);
    assert.match(paymentFailureMessage('USER_CANCEL'), /취소했습니다/);
    assert.match(paymentFailureMessage('<img>'), /완료되지 않았습니다/);
});

test('Toss SDK parameters retain server payment identity, amount and redirect origin', () => {
    const result = buildTossPaymentParams(
        {
            method: 'CARD',
            currency: 'KRW',
            amount: 64800,
            orderId: 'TFPG_server-id',
            orderName: '상품 외 1건',
            successUrl: 'http://localhost:5173/pay/success',
            failUrl: 'http://localhost:5173/pay/fail',
        },
        { flow: 'mobile', orderNumber: 'TF-order-1' },
    );
    assert.deepEqual(result.amount, { currency: 'KRW', value: 64800 });
    assert.equal(result.orderId, 'TFPG_server-id');
    assert.equal(result.windowTarget, 'self');
    assert.equal(new URL(result.successUrl).searchParams.get('orderNumber'), 'TF-order-1');
    assert.equal(new URL(result.successUrl).searchParams.get('flow'), 'mobile');
    const pcResult = buildTossPaymentParams(
        {
            method: 'CARD',
            currency: 'KRW',
            amount: 64800,
            orderId: 'TFPG_server-pc',
            orderName: '상품',
            successUrl: 'http://localhost:5173/pay/success',
            failUrl: 'http://localhost:5173/pay/fail',
        },
        { flow: 'pc', orderNumber: 'TF-order-pc' },
    );
    assert.equal(new URL(pcResult.successUrl).searchParams.get('flow'), 'pc');
    assert.equal(new URL(pcResult.failUrl).origin, 'http://localhost:5173');
    assert.equal(new URL(pcResult.failUrl).searchParams.get('flow'), 'pc');
    assert.equal(new URL(pcResult.failUrl).searchParams.get('orderNumber'), 'TF-order-pc');
    assert.throws(() =>
        buildTossPaymentParams({
            method: 'CARD',
            currency: 'KRW',
            amount: 1,
            orderId: 'id',
            orderName: 'x',
            successUrl: 'javascript:alert(1)',
            failUrl: 'http://localhost:5173/fail',
        }),
    );
});

test('PC direct payment eligibility does not depend on QR issuance or QR expiry', () => {
    assert.equal(
        canStartDirectPayment({
            orderStatus: 'PENDING_PAYMENT',
            secondsRemaining: 120,
            requesting: false,
            clientKey: 'test_ck_frontend',
            qrAvailable: false,
            qrIssueFailed: true,
        }),
        true,
    );
    assert.equal(
        canStartDirectPayment({
            orderStatus: 'PENDING_PAYMENT',
            secondsRemaining: 0,
            requesting: false,
            clientKey: 'test_ck_frontend',
        }),
        false,
    );
});

test('QR memory cache expires without storing a reusable token in web storage', () => {
    const orderNumber = `TF-cache-${Date.now()}`;
    cachePaymentQr(orderNumber, {
        paymentUrl: 'http://localhost:5173/pay/mobile#token=secret',
        expiresAt: 2000,
        qrExpiresAt: '1970-01-01T00:00:02Z',
    });
    assert.ok(getCachedPaymentQr(orderNumber, 1000));
    assert.equal(getCachedPaymentQr(orderNumber, 2000), null);
    clearCachedPaymentQr(orderNumber);
});

test('duplicate callback confirmation shares one promise and payment status copy keeps unknown state unresolved', async () => {
    const callback = { orderId: `TFPG_${Date.now()}`, paymentKey: 'pay-key-unique', amount: 1000 };
    let calls = 0;
    const confirm = async () => {
        calls += 1;
        return { status: 202 };
    };
    const [first, second] = await Promise.all([
        confirmTossCallbackOnce(callback, confirm),
        confirmTossCallbackOnce(callback, confirm),
    ]);
    assert.equal(calls, 1);
    assert.equal(first, second);
    assert.match(paymentStatusMessage('PAYMENT_PROCESSING', 'UNKNOWN'), /새 결제를 시작하지 말고/);
});

test('callback idempotency is scoped by the selected PC or mobile authentication flow', async () => {
    const callback = {
        orderId: `TFPG_scope_${Date.now()}`,
        paymentKey: 'pay-key-scope',
        amount: 1000,
    };
    let calls = 0;
    const confirm = async () => ({ status: ++calls });
    const pc = await confirmTossCallbackOnce(callback, confirm, 'pc');
    const mobile = await confirmTossCallbackOnce(callback, confirm, 'mobile');
    assert.equal(pc.status, 1);
    assert.equal(mobile.status, 2);
});

test('only server HTTP 200 with PAID and DONE confirms payment while 202 stays unresolved', () => {
    assert.equal(
        isConfirmedPaymentResponse({
            status: 200,
            data: { orderStatus: 'PAID', paymentStatus: 'DONE' },
        }),
        true,
    );
    assert.equal(
        isConfirmedPaymentResponse({
            status: 202,
            data: { orderStatus: 'PAYMENT_PROCESSING', paymentStatus: 'UNKNOWN' },
        }),
        false,
    );
    assert.equal(
        isUncertainPaymentResponse({ status: 202, data: { orderStatus: 'PAYMENT_PROCESSING' } }),
        true,
    );
    assert.equal(isConfirmedPaymentResponse({ status: 200, data: { orderStatus: 'PAID' } }), false);
});

test('mobile totals use stored server values and never infer shipping fee from item totals', () => {
    assert.equal(mobileShippingFee({ shippingFee: 10100, amount: 198240 }), 10100);
    assert.equal(mobileShippingFee({ shippingFee: null, amount: 198240 }), null);
    assert.equal(mobileShippingFee({ amount: 198240, items: [{ totalPrice: 128340 }] }), null);
    assert.equal(mobileShippingFee({ amount: 100, items: [{ totalPrice: 200 }] }), null);
    assert.deepEqual(
        mobilePaymentAmounts({
            totalProductAmount: 188140,
            shippingFee: 10100,
            totalAmount: 198240,
        }),
        { totalProductAmount: 188140, shippingFee: 10100, totalAmount: 198240 },
    );
    assert.deepEqual(mobilePaymentAmounts({ amount: 198240 }), {
        totalProductAmount: null,
        shippingFee: null,
        totalAmount: 198240,
    });
});

test('recipient phone masking keeps only a short prefix and last four digits', () => {
    assert.equal(maskRecipientPhone('01012345678'), '010-****-5678');
    assert.equal(maskRecipientPhone('02-1234-5678'), '02-****-5678');
    assert.equal(maskRecipientPhone('123'), '연락처 비공개');
});

test('mobile and completed payment views can display snapshot image URLs with a local fallback', () => {
    const item = { imageUrl: 'https://images.example.test/order-snapshot.jpg' };
    assert.equal(paymentItemImageUrl(item), item.imageUrl);
    assert.equal(paymentItemImageUrl(item, true), null);
    assert.equal(paymentItemImageUrl({ imageUrl: null }), null);
    assert.equal(formatWon(421040), '421,040원');
});

test('mobile session recovery marker stores no QR or payment credential and gates old cookie recovery', () => {
    const storage = new Map();
    const storageApi = {
        getItem: (key) => storage.get(key) ?? null,
        setItem: (key, value) => storage.set(key, value),
        removeItem: (key) => storage.delete(key),
    };
    assert.equal(hasConfirmedMobilePaymentSession(storageApi), false);
    markMobilePaymentSessionConfirmed(true, storageApi);
    assert.equal(hasConfirmedMobilePaymentSession(storageApi), true);
    assert.deepEqual([...storage.values()], ['1']);
    markMobilePaymentSessionConfirmed(false, storageApi);
    assert.equal(hasConfirmedMobilePaymentSession(storageApi), false);
});

test('payment context accepts only safe order numbers and explicit PC mode', () => {
    assert.deepEqual(parsePaymentContext('?orderNumber=TF-123&flow=pc'), {
        orderNumber: 'TF-123',
        flow: 'pc',
    });
    assert.deepEqual(parsePaymentContext('?orderNumber=%3Cscript%3E&flow=unknown'), {
        orderNumber: null,
        flow: 'mobile',
    });
    assert.deepEqual(parsePaymentContext('?orderNumber=TF-direct&flow=pc'), {
        orderNumber: 'TF-direct',
        flow: 'pc',
    });
});
