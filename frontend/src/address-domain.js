export const KOREAN_PHONE_PATTERN =
    /^(?:02|0[3-6][1-5]|070|080|050[2-8]|01[016789])[- ]?\d{3,4}[- ]?\d{4}$/;

export function normalizeAddressPhone(value) {
    return String(value || '')
        .trim()
        .replace(/[\s-]/g, '');
}

export function formatAddressPhoneInput(value) {
    const digits = String(value || '')
        .replace(/\D/g, '')
        .slice(0, 12);
    const prefixLength = digits.startsWith('02') ? 2 : /^050[2-8]/.test(digits) ? 4 : 3;
    const prefix = digits.slice(0, prefixLength);
    const rest = digits.slice(prefixLength);
    if (!rest) return prefix;
    if (rest.length <= 4) return `${prefix}-${rest}`;
    const middleLength = rest.length - 4;
    return `${prefix}-${rest.slice(0, middleLength)}-${rest.slice(middleLength)}`;
}

export function validateAddressForm(form) {
    const errors = {};
    if (!String(form.addressName || '').trim()) errors.addressName = '배송지명을 입력해주세요.';
    if (!String(form.recipientName || '').trim())
        errors.recipientName = '수령인 이름을 입력해주세요.';
    if (!KOREAN_PHONE_PATTERN.test(String(form.recipientPhone || '').trim())) {
        errors.recipientPhone = '올바른 국내 전화번호를 입력해주세요.';
    }
    if (!/^\d{5}$/.test(String(form.postalCode || '').trim())) {
        errors.postalCode = '우편번호는 숫자 5자리여야 합니다.';
    }
    if (!String(form.address || '').trim()) errors.address = '주소를 입력해주세요.';
    if (String(form.addressName || '').trim().length > 50) {
        errors.addressName = '배송지명은 50자 이하여야 합니다.';
    }
    if (String(form.recipientName || '').trim().length > 50) {
        errors.recipientName = '수령인 이름은 50자 이하여야 합니다.';
    }
    if (String(form.address || '').trim().length > 255)
        errors.address = '주소는 255자 이하여야 합니다.';
    if (String(form.addressDetail || '').trim().length > 255) {
        errors.addressDetail = '상세 주소는 255자 이하여야 합니다.';
    }
    return errors;
}

export function mapKakaoPostcodeResult(data) {
    const selected = data?.userSelectedType === 'R' ? data.roadAddress : data?.jibunAddress;
    const address = String(selected || data?.address || '').trim();
    const extra = [];
    if (data?.userSelectedType === 'R') {
        if (data.bname && /[동로가]$/.test(data.bname)) extra.push(data.bname);
        if (data.buildingName && data.apartment === 'Y') extra.push(data.buildingName);
    }
    const suffix = extra.length ? ` (${extra.join(', ')})` : '';
    return {
        postalCode: String(data?.zonecode || '').trim(),
        address: `${address}${suffix}`,
    };
}

export function sortAddresses(addresses = []) {
    return [...addresses].sort((first, second) => {
        const byDefault = Number(Boolean(second.isDefault)) - Number(Boolean(first.isDefault));
        return byDefault || Number(second.addressId) - Number(first.addressId);
    });
}
