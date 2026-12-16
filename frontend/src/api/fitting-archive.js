import { request } from './client.js';

const fittingPath = (fittingId) => `/virtual-fittings/${encodeURIComponent(fittingId)}`;

export function saveVirtualFitting(fittingId) {
    return request(`${fittingPath(fittingId)}/save`, { method: 'PUT' });
}

export function unsaveVirtualFitting(fittingId) {
    return request(`${fittingPath(fittingId)}/save`, { method: 'DELETE' });
}

export function getSavedVirtualFittings({ page = 1, size = 20, signal } = {}) {
    const query = new URLSearchParams({ page: String(page), size: String(size) });
    return request(`/virtual-fittings/saved?${query}`, { signal });
}

export function deleteVirtualFitting(fittingId) {
    return request(fittingPath(fittingId), { method: 'DELETE' });
}
