import { request } from './client.js';

const addressPath = (addressId) => `/addresses/${encodeURIComponent(addressId)}`;

export function getAddresses() {
    return request('/addresses');
}

export function getAddress(addressId) {
    return request(addressPath(addressId));
}

export function createAddress(data) {
    return request('/addresses', { method: 'POST', body: data });
}

export function updateAddress(addressId, data) {
    return request(addressPath(addressId), { method: 'PATCH', body: data });
}

export function deleteAddress(addressId) {
    return request(addressPath(addressId), { method: 'DELETE' });
}

export function setDefaultAddress(addressId) {
    return request(`${addressPath(addressId)}/default`, { method: 'PATCH' });
}
