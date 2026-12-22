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
