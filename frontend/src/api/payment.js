import { request } from './client.js';

const mobileSessionOptions = { auth: false, credentials: 'include' };
const memberSessionOptions = { credentials: 'omit' };

export function issuePaymentQr(orderNumber) {
    return request('/payments/qr', {
        method: 'POST',
        body: { orderNumber },
    });
}

export function exchangePaymentQr(token) {
    return request('/payments/qr/exchange', {
        ...mobileSessionOptions,
        method: 'POST',
        body: { token },
    });
}

export function getMobilePayment() {
    return request('/payments/mobile', mobileSessionOptions);
}

export function getMobilePaymentStatus() {
    return request('/payments/mobile/status', mobileSessionOptions);
}

export function preparePayment(orderNumber, { mobileSession = false } = {}) {
    return request('/payments/prepare', {
        ...(mobileSession ? mobileSessionOptions : memberSessionOptions),
        method: 'POST',
        body: orderNumber ? { orderNumber } : undefined,
    });
}

export function confirmPayment({ paymentKey, orderId, amount }, { mobileSession = false } = {}) {
    return request('/payments/confirm', {
        ...(mobileSession ? mobileSessionOptions : memberSessionOptions),
        method: 'POST',
        body: { paymentKey, orderId, amount },
        acceptedStatuses: [202],
        includeStatus: true,
    });
}
