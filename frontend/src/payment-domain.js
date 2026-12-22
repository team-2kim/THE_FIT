const PAYMENT_ORDER_STATUSES = new Set([
    'PENDING_PAYMENT',
    'PAYMENT_PROCESSING',
    'PAID',
    'PAYMENT_FAILED',
    'EXPIRED',
    'PREPARING',
    'SHIPPING',
    'DELIVERED',
    'CANCEL_PENDING',
    'CANCELED',
]);

const FAILURE_MESSAGES = {
    USER_CANCEL: '결제를 취소했습니다. 주문은 결제 대기 상태로 남아 있습니다.',
    PAYMENT_REQUEST_ABORTED: '결제창을 닫았습니다. 결제 여부를 서버에서 확인해 주세요.',
    PAYMENT_ORDER_EXPIRED: '주문 결제 시간이 만료되었습니다.',
    PAYMENT_SESSION_INVALID: '모바일 결제 세션이 만료되었습니다. QR 코드를 다시 스캔해 주세요.',
    INVALID_CARD: '카드 정보를 확인하거나 다른 결제 수단을 선택해 주세요.',
    NOT_SUPPORTED_CARD: '현재 사용할 수 없는 카드입니다. 다른 결제 수단을 선택해 주세요.',
};

function singleValue(params, name) {
    const values = params.getAll(name);
    if (values.length !== 1) return { valid: false, value: null };
    return { valid: true, value: values[0] };
}

export function parseQrTokenHash(hash) {
    const source = String(hash || '').replace(/^#/, '');
    if (!source) return { status: 'missing', token: null };
    const params = new URLSearchParams(source);
    const result = singleValue(params, 'token');
    if (!result.valid || !/^[A-Za-z0-9_-]{43}$/.test(result.value)) {
        return { status: 'invalid', token: null };
    }
    return { status: 'valid', token: result.value };
}

export function clearUrlFragment(locationRef, historyRef) {
    if (!locationRef || !historyRef?.replaceState) return;
    const cleanUrl = `${locationRef.pathname || '/'}${locationRef.search || ''}`;
    historyRef.replaceState(historyRef.state, '', cleanUrl);
}

export function parseTossSuccessQuery(search) {
    const params = new URLSearchParams(String(search || '').replace(/^\?/, ''));
    const paymentKey = singleValue(params, 'paymentKey');
    const orderId = singleValue(params, 'orderId');
    const amount = singleValue(params, 'amount');
    if (!paymentKey.valid || !orderId.valid || !amount.valid) {
        return { valid: false, reason: 'missing-or-duplicate' };
    }

    const amountValue = /^\d+$/.test(amount.value) ? Number(amount.value) : NaN;
    if (
        !paymentKey.value ||
        paymentKey.value.length > 200 ||
        /[\u0000-\u0020]/.test(paymentKey.value) ||
        !/^[A-Za-z0-9_=-]{6,64}$/.test(orderId.value) ||
        !Number.isSafeInteger(amountValue) ||
        amountValue <= 0
    ) {
        return { valid: false, reason: 'invalid-value' };
    }
    return {
        valid: true,
        paymentKey: paymentKey.value,
        orderId: orderId.value,
        amount: amountValue,
    };
}

export function parsePaymentContext(search) {
    const params = new URLSearchParams(String(search || '').replace(/^\?/, ''));
    const orderNumber = singleValue(params, 'orderNumber');
    const flow = singleValue(params, 'flow');
    const safeOrderNumber =
        orderNumber.valid && /^TF-[A-Za-z0-9-]{1,60}$/.test(orderNumber.value)
            ? orderNumber.value
            : null;
    return {
        orderNumber: safeOrderNumber,
        flow: flow.valid && flow.value === 'pc' ? 'pc' : 'mobile',
    };
}

export function parseTossFailureCode(search) {
    const params = new URLSearchParams(String(search || '').replace(/^\?/, ''));
    const result = singleValue(params, 'code');
    if (!result.valid || !/^[A-Z0-9_]{1,100}$/.test(result.value)) return null;
    return result.value;
}

export function cleanPaymentRedirectUrl(locationRef, historyRef, path, context = {}) {
    if (!locationRef || !historyRef?.replaceState) return;
    const params = new URLSearchParams();
    if (context.orderNumber && /^TF-[A-Za-z0-9-]{1,60}$/.test(context.orderNumber)) {
        params.set('orderNumber', context.orderNumber);
    }
    if (context.flow === 'pc' || context.flow === 'mobile') params.set('flow', context.flow);
    const query = params.toString();
    historyRef.replaceState(historyRef.state, '', `${path}${query ? `?${query}` : ''}`);
}

export function buildTossPaymentParams(prepared, { flow = 'mobile', orderNumber } = {}) {
    const amount = Number(prepared?.amount);
    if (
        prepared?.method !== 'CARD' ||
        prepared?.currency !== 'KRW' ||
        !Number.isSafeInteger(amount) ||
        amount <= 0 ||
        !prepared?.orderId ||
        !prepared?.orderName ||
        !prepared?.successUrl ||
        !prepared?.failUrl
    ) {
        throw new Error('서버가 반환한 결제 정보가 올바르지 않습니다.');
    }

    const addContext = (rawUrl) => {
        const baseOrigin = globalThis.location?.origin;
        const url = baseOrigin ? new URL(rawUrl, baseOrigin) : new URL(rawUrl);
        if (!['https:', 'http:'].includes(url.protocol)) {
            throw new Error('결제 결과 주소를 확인할 수 없습니다.');
        }
        if (orderNumber && /^TF-[A-Za-z0-9-]{1,60}$/.test(orderNumber)) {
            url.searchParams.set('orderNumber', orderNumber);
        }
        url.searchParams.set('flow', flow === 'pc' ? 'pc' : 'mobile');
        return url.toString();
    };

    return {
        method: prepared.method,
        amount: { currency: prepared.currency, value: amount },
        orderId: prepared.orderId,
        orderName: prepared.orderName,
        successUrl: addContext(prepared.successUrl),
        failUrl: addContext(prepared.failUrl),
        windowTarget: 'self',
    };
}

export function canStartDirectPayment({ orderStatus, secondsRemaining, requesting, clientKey }) {
    return (
        orderStatus === 'PENDING_PAYMENT' &&
        Number.isFinite(secondsRemaining) &&
        secondsRemaining > 0 &&
        !requesting &&
        typeof clientKey === 'string' &&
        clientKey.startsWith('test_ck_')
    );
}

export function paymentFailureMessage(code) {
    if (typeof code !== 'string') return '결제가 완료되지 않았습니다. 주문 상태를 확인해 주세요.';
    return FAILURE_MESSAGES[code] || '결제가 완료되지 않았습니다. 주문 상태를 확인해 주세요.';
}

export function paymentStatusMessage(orderStatus, paymentStatus) {
    const messages = {
        PENDING_PAYMENT: '결제를 기다리고 있습니다.',
        PAYMENT_PROCESSING:
            paymentStatus === 'UNKNOWN'
                ? '결제 결과를 확인하고 있습니다. 새 결제를 시작하지 말고 잠시 기다려 주세요.'
                : '결제 승인 결과를 확인하고 있습니다.',
        PAID: '결제가 확인되었습니다.',
        PAYMENT_FAILED: '결제가 승인되지 않았습니다.',
        EXPIRED: '주문 결제 시간이 만료되었습니다.',
        PREPARING: '상품을 준비하고 있습니다.',
        SHIPPING: '상품을 배송 중입니다.',
        DELIVERED: '배송이 완료되었습니다.',
        CANCEL_PENDING: '주문 취소를 확인하고 있습니다.',
        CANCELED: '주문이 취소되었습니다.',
    };
    return messages[orderStatus] || '주문 상태를 확인하고 있습니다.';
}

export function isConfirmedPaymentResponse(response) {
    return (
        response?.status === 200 &&
        response.data?.orderStatus === 'PAID' &&
        response.data?.paymentStatus === 'DONE'
    );
}

export function isUncertainPaymentResponse(response) {
    return (
        response?.status === 202 ||
        response?.data?.orderStatus === 'PAYMENT_PROCESSING' ||
        response?.data?.paymentStatus === 'UNKNOWN'
    );
}

export function isKnownPaymentOrderStatus(status) {
    return PAYMENT_ORDER_STATUSES.has(status);
}

export function mobileShippingFee(payment) {
    if (payment?.shippingFee === null || payment?.shippingFee === undefined) return null;
    const fee = Number(payment?.shippingFee);
    return Number.isSafeInteger(fee) && fee >= 0 ? fee : null;
}

export function mobilePaymentAmounts(payment) {
    const safeAmount = (value) => {
        if (value === null || value === undefined || value === '') return null;
        const amount = Number(value);
        return Number.isSafeInteger(amount) && amount >= 0 ? amount : null;
    };
    return {
        totalProductAmount: safeAmount(payment?.totalProductAmount),
        shippingFee: mobileShippingFee(payment),
        totalAmount: safeAmount(payment?.totalAmount ?? payment?.amount),
    };
}

export function paymentItemImageUrl(item, failed = false) {
    if (failed || typeof item?.imageUrl !== 'string' || item.imageUrl.trim() === '') return null;
    return item.imageUrl;
}

export function maskRecipientPhone(value) {
    const digits = String(value || '').replace(/\D/g, '');
    if (digits.length < 7) return value ? '연락처 비공개' : '';
    const prefixLength = digits.startsWith('02') ? 2 : 3;
    return `${digits.slice(0, prefixLength)}-****-${digits.slice(-4)}`;
}

const qrCache = new Map();
const confirmPromises = new Map();
const MOBILE_SESSION_MARKER = 'thefit.mobile-payment-session-confirmed.v1';

export function markMobilePaymentSessionConfirmed(confirmed, storage) {
    try {
        const targetStorage = storage || globalThis.sessionStorage;
        if (!targetStorage) return;
        if (confirmed) targetStorage.setItem(MOBILE_SESSION_MARKER, '1');
        else targetStorage.removeItem(MOBILE_SESSION_MARKER);
    } catch {
        // Cookie authentication still works when session storage is unavailable.
    }
}

export function hasConfirmedMobilePaymentSession(storage) {
    try {
        const targetStorage = storage || globalThis.sessionStorage;
        return targetStorage?.getItem(MOBILE_SESSION_MARKER) === '1';
    } catch {
        return false;
    }
}

export function getCachedPaymentQr(orderNumber, now = Date.now()) {
    const entry = qrCache.get(String(orderNumber));
    if (!entry || entry.expiresAt <= now) {
        qrCache.delete(String(orderNumber));
        return null;
    }
    return entry;
}

export function cachePaymentQr(orderNumber, entry) {
    if (!orderNumber || !entry?.paymentUrl || !Number.isFinite(entry?.expiresAt)) return;
    qrCache.set(String(orderNumber), { ...entry });
}

export function clearCachedPaymentQr(orderNumber) {
    qrCache.delete(String(orderNumber));
}

export function confirmTossCallbackOnce(callback, confirm, scope = '') {
    const key = `${scope}:${callback.orderId}:${callback.paymentKey}:${callback.amount}`;
    if (!confirmPromises.has(key)) {
        const promise = Promise.resolve().then(() => confirm(callback));
        confirmPromises.set(key, promise);
        promise.catch(() => confirmPromises.delete(key));
    }
    return confirmPromises.get(key);
}
