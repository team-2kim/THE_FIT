const PRODUCT_DETAIL_FIELDS = [
    ['핏', 'fit'],
    ['기장', 'length'],
    ['넥라인', 'neckline'],
    ['소재', 'material'],
];

export function normalizeOptionalProductText(value) {
    if (value === null || value === undefined) return '';
    return String(value).trim();
}

export function getProductDetailAttributes(product) {
    return PRODUCT_DETAIL_FIELDS.flatMap(([label, key]) => {
        const value = normalizeOptionalProductText(product?.[key]);
        return value ? [{ label, key, value }] : [];
    });
}
