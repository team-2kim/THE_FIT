import { request } from './client.js';

export function createVirtualFitting(productIds) {
    return request('/virtual-fittings', {
        method: 'POST',
        body: { productIds },
    });
}

export function getVirtualFitting(fittingId, { signal } = {}) {
    return request(`/virtual-fittings/${encodeURIComponent(fittingId)}`, { signal });
}

export function getVirtualFittingOriginalImage(imageId, { signal } = {}) {
    const query = new URLSearchParams({ imageId: String(imageId) });
    return request(`/members/me/images/active/content?${query}`, {
        responseType: 'blob',
        signal,
    });
}
