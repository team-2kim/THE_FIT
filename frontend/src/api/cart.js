import { request } from './client.js';

const itemPath = (cartItemId) => `/cart/items/${encodeURIComponent(cartItemId)}`;

export function getCartItems() {
    return request('/cart/items');
}

export function addCartItem(productOptionId, quantity = 1) {
    return request('/cart/items', {
        method: 'POST',
        body: { productOptionId, quantity },
    });
}

export function addCartItemsBatch(items) {
    return request('/cart/items/batch', {
        method: 'POST',
        body: { items },
    });
}

export function updateCartItem(cartItemId, quantity) {
    return request(itemPath(cartItemId), {
        method: 'PATCH',
        body: { quantity },
    });
}

export function deleteCartItem(cartItemId) {
    return request(itemPath(cartItemId), { method: 'DELETE' });
}

export function clearCart() {
    return request('/cart/items', { method: 'DELETE' });
}
