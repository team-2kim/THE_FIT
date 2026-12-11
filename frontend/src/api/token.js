const ACCESS_TOKEN_KEY = 'the-fit-access-token';

export function getAccessToken() {
    return sessionStorage.getItem(ACCESS_TOKEN_KEY);
}

export function setAccessToken(token) {
    if (typeof token !== 'string' || !token.trim()) {
        throw new Error('유효하지 않은 인증 토큰입니다.');
    }

    sessionStorage.setItem(ACCESS_TOKEN_KEY, token);
}

export function clearAccessToken() {
    sessionStorage.removeItem(ACCESS_TOKEN_KEY);
}
