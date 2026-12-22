import { request } from './client.js';

const orderPath = (orderNumber) => `/orders/${encodeURIComponent(orderNumber)}`;
const orderRequestPath = (orderRequestId) =>
    `/orders/requests/${encodeURIComponent(orderRequestId)}`;

export function previewOrder(data) {
    return request('/orders/preview', { method: 'POST', body: data });
}

export function createOrder(data) {
    return request('/orders', { method: 'POST', body: data });
}

export function getOrderByRequestId(orderRequestId) {
    return request(orderRequestPath(orderRequestId));
}

export function getOrder(orderNumber) {
    return request(orderPath(orderNumber));
}

export function getOrderStatus(orderNumber) {
    return request(`${orderPath(orderNumber)}/status`);
}

export function getOrders(filters = {}) {
    const params = new URLSearchParams(
        Object.entries(filters).filter(([, value]) => value !== '' && value != null),
    );
    const query = params.toString();
    return request(`/orders${query ? `?${query}` : ''}`);
}

export function getOrderDelivery(orderNumber) {
    return request(`${orderPath(orderNumber)}/delivery`);
}
