export const CHECKOUT_DRAFT_KEY = 'the-fit.checkout-draft.v1';

const positiveId = (value) => Number.isSafeInteger(Number(value)) && Number(value) > 0;

export function normalizeOrderTarget(target) {
    if (target?.orderType === 'DIRECT') {
        const items = Array.isArray(target.items)
            ? target.items.map(({ productOptionId, quantity }) => ({
                  productOptionId: Number(productOptionId),
                  quantity: Number(quantity),
              }))
            : [];
        if (
            items.length === 0 ||
            items.length > 50 ||
            items.some((item) => !positiveId(item.productOptionId) || !positiveId(item.quantity)) ||
            new Set(items.map((item) => item.productOptionId)).size !== items.length
        ) {
            return null;
        }
        return { orderType: 'DIRECT', items };
    }

    if (target?.orderType === 'CART') {
        const cartItemIds = Array.isArray(target.cartItemIds) ? target.cartItemIds.map(Number) : [];
        if (
            cartItemIds.length === 0 ||
            cartItemIds.length > 50 ||
            cartItemIds.some((id) => !positiveId(id)) ||
            new Set(cartItemIds).size !== cartItemIds.length
        ) {
            return null;
        }
        return { orderType: 'CART', cartItemIds };
    }

    return null;
}

function getStorage(storage) {
    if (storage) return storage;
    try {
        return globalThis.sessionStorage || null;
    } catch {
        return null;
    }
}

export function readCheckoutDraft(memberId, storage) {
    const targetStorage = getStorage(storage);
    if (!targetStorage || !memberId) return null;

    try {
        const draft = JSON.parse(targetStorage.getItem(CHECKOUT_DRAFT_KEY) || 'null');
        const target = normalizeOrderTarget(draft);
        if (!target || String(draft.memberId) !== String(memberId)) {
            targetStorage.removeItem(CHECKOUT_DRAFT_KEY);
            return null;
        }
        return {
            version: 1,
            memberId: String(memberId),
            ...target,
            selectedAddressId: draft.selectedAddressId || null,
            attempt: draft.attempt || null,
        };
    } catch {
        targetStorage.removeItem(CHECKOUT_DRAFT_KEY);
        return null;
    }
}

export function writeCheckoutDraft(draft, storage) {
    const targetStorage = getStorage(storage);
    const target = normalizeOrderTarget(draft);
    if (!targetStorage || !draft?.memberId || !target) return false;
    try {
        targetStorage.setItem(
            CHECKOUT_DRAFT_KEY,
            JSON.stringify({
                version: 1,
                memberId: String(draft.memberId),
                ...target,
                selectedAddressId: draft.selectedAddressId || null,
                attempt: draft.attempt || null,
            }),
        );
        return true;
    } catch {
        return false;
    }
}

export function clearCheckoutDraft(storage) {
    const targetStorage = getStorage(storage);
    try {
        targetStorage?.removeItem(CHECKOUT_DRAFT_KEY);
    } catch {
        // The in-memory checkout can continue when session storage is unavailable.
    }
}

export function beginCheckout(memberId, target, storage) {
    const existing = readCheckoutDraft(memberId, storage);
    if (existing?.attempt) return { draft: existing, resumed: true };

    const normalizedTarget = normalizeOrderTarget(target);
    if (!normalizedTarget) return { draft: null, resumed: false };
    const draft = { memberId: String(memberId), ...normalizedTarget, attempt: null };
    if (!writeCheckoutDraft(draft, storage)) return { draft: null, resumed: false };
    return { draft, resumed: false };
}

export function normalizeDeliveryRequest(value) {
    const trimmed = String(value || '').trim();
    return trimmed || null;
}

export function createOrderPayload({
    draft,
    orderRequestId,
    addressId,
    deliveryRequest,
    expectedTotalAmount,
}) {
    return {
        orderRequestId,
        orderType: draft.orderType,
        ...(draft.orderType === 'CART'
            ? { cartItemIds: [...draft.cartItemIds] }
            : { items: draft.items.map((item) => ({ ...item })) }),
        addressId: Number(addressId),
        deliveryRequest: normalizeDeliveryRequest(deliveryRequest),
        expectedTotalAmount: Number(expectedTotalAmount),
    };
}

export async function orderRequestFingerprint(payload, cryptoApi = globalThis.crypto) {
    if (!cryptoApi?.subtle || typeof TextEncoder === 'undefined') {
        throw new Error('이 브라우저에서는 안전한 주문 재시도 확인을 사용할 수 없습니다.');
    }

    const identity = {
        orderType: payload.orderType,
        ...(payload.orderType === 'CART'
            ? { cartItemIds: payload.cartItemIds }
            : { items: payload.items }),
        addressId: payload.addressId,
        deliveryRequest: normalizeDeliveryRequest(payload.deliveryRequest),
        expectedTotalAmount: payload.expectedTotalAmount,
    };
    const bytes = new TextEncoder().encode(JSON.stringify(identity));
    const digest = await cryptoApi.subtle.digest('SHA-256', bytes);
    return [...new Uint8Array(digest)].map((value) => value.toString(16).padStart(2, '0')).join('');
}

export function createOrderRequestId(cryptoApi = globalThis.crypto) {
    if (typeof cryptoApi?.randomUUID === 'function') return cryptoApi.randomUUID();
    if (typeof cryptoApi?.getRandomValues !== 'function') {
        throw new Error('안전한 주문 식별자를 생성할 수 없습니다.');
    }

    const bytes = cryptoApi.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = [...bytes].map((value) => value.toString(16).padStart(2, '0'));
    return `${hex.slice(0, 4).join('')}-${hex.slice(4, 6).join('')}-${hex.slice(6, 8).join('')}-${hex.slice(8, 10).join('')}-${hex.slice(10).join('')}`;
}

export function formatWon(value) {
    return `${Number(value || 0).toLocaleString('ko-KR')}원`;
}

export function formatSeoulDate(value) {
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return '';
    return new Intl.DateTimeFormat('ko-KR', {
        timeZone: 'Asia/Seoul',
        year: 'numeric',
        month: 'long',
        day: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
    }).format(date);
}

export function remainingSeconds(paymentExpiresAt, now = Date.now()) {
    const expiresAt = Date.parse(paymentExpiresAt);
    if (!Number.isFinite(expiresAt)) return null;
    return Math.max(0, Math.ceil((expiresAt - now) / 1000));
}

export function formatCountdown(seconds) {
    if (!Number.isFinite(seconds)) return '--:--';
    const safeSeconds = Math.max(0, Math.floor(seconds));
    const minutes = Math.floor(safeSeconds / 60);
    const remaining = safeSeconds % 60;
    return `${String(minutes).padStart(2, '0')}:${String(remaining).padStart(2, '0')}`;
}

const statusCopy = {
    PENDING_PAYMENT: '결제 대기 중',
    PAYMENT_PROCESSING: '결제 확인 중',
    PAID: '결제가 확인되었습니다.',
    PAYMENT_FAILED: '결제에 실패했습니다.',
    EXPIRED: '결제 시간이 만료되었습니다.',
    PREPARING: '상품을 준비하고 있습니다.',
    SHIPPING: '상품을 배송 중입니다.',
    DELIVERED: '배송이 완료되었습니다.',
    CANCEL_PENDING: '주문 취소를 확인하고 있습니다.',
    CANCELED: '주문이 취소되었습니다.',
};

export function orderStatusMessage(status) {
    return statusCopy[status] || '주문 상태를 확인하고 있습니다.';
}

export function isOrderStatusPollingComplete(status) {
    return !['PENDING_PAYMENT', 'PAYMENT_PROCESSING'].includes(status);
}
