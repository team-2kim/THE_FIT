import { request } from './client.js';

export function createStylingReport(fittingId, { signal } = {}) {
    return request(`/virtual-fittings/${encodeURIComponent(fittingId)}/styling-report`, {
        method: 'POST',
        signal,
    });
}

export function getStylingReport(fittingId, { signal } = {}) {
    return request(`/virtual-fittings/${encodeURIComponent(fittingId)}/styling-report`, {
        signal,
    });
}
