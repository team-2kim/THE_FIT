import { getAccessToken, clearAccessToken } from './token.js';

const API_BASE = import.meta.env?.VITE_API_BASE || '/api';

export class ApiError extends Error {
    constructor(message, status, code) {
        super(message);

        this.name = 'ApiError';
        this.status = status;
        this.code = code;
    }
}

export async function request(
    path,
    {
        method = 'GET',
        body,
        auth = true,
        responseType = 'json',
        signal,
        credentials = 'same-origin',
        acceptedStatuses = [],
        includeStatus = false,
    } = {},
) {
    const headers = {};

    const multipart = body instanceof FormData;

    const token = auth ? getAccessToken() : null;

    if (token) {
        headers.Authorization = `Bearer ${token}`;
    }

    if (body !== undefined && !multipart) {
        headers['Content-Type'] = 'application/json';
    }

    let response;

    try {
        response = await fetch(`${API_BASE}${path}`, {
            method,
            headers,
            body: body === undefined ? undefined : multipart ? body : JSON.stringify(body),
            signal,
            credentials,
        });
    } catch (error) {
        if (error?.name === 'AbortError') throw error;
        throw new ApiError('서버에 연결할 수 없습니다.', 0, 'NETWORK_ERROR');
    }

    if (!response.ok && !acceptedStatuses.includes(response.status)) {
        const payload = await response.json().catch(() => null);

        if (response.status === 401 && token && getAccessToken() === token) {
            clearAccessToken();
        }

        throw new ApiError(
            payload?.error?.message || `요청 실패 (${response.status})`,
            response.status,
            payload?.error?.code || 'HTTP_ERROR',
        );
    }

    if (response.status === 204) {
        return includeStatus ? { status: response.status, data: null } : null;
    }

    if (responseType === 'blob') {
        const data = await response.blob();
        return includeStatus ? { status: response.status, data } : data;
    }

    const payload = await response.json().catch(() => null);

    if (payload?.success !== true) {
        throw new ApiError(
            payload?.error?.message || '올바르지 않은 서버 응답입니다.',
            response.status,
            payload?.error?.code || 'INVALID_RESPONSE',
        );
    }

    const data = payload.data ?? null;
    return includeStatus ? { status: response.status, data } : data;
}
