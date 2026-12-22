export function filterProducts(items, { categoryId, styleId, q = '', sort = 'new' } = {}) {
    const result = items.filter(
        (p) =>
            p.status === 'ON_SALE' &&
            (!categoryId || p.categoryId === Number(categoryId)) &&
            (!styleId || p.styleId === Number(styleId)) &&
            p.productName.toLowerCase().includes(q.trim().toLowerCase()),
    );
    return result.sort((a, b) => {
        const byPrice =
            sort === 'low'
                ? Number(a.price) - Number(b.price)
                : sort === 'high'
                  ? Number(b.price) - Number(a.price)
                  : 0;
        return byPrice || Number(b.productId) - Number(a.productId);
    });
}
export function getCatalogCategories(categories, categoryId) {
    const selected = categories.find((category) => category.categoryId === Number(categoryId));
    const parentCategoryId = selected?.parentCategoryId ?? selected?.categoryId;
    const subcategories = parentCategoryId
        ? categories.filter((category) => category.parentCategoryId === parentCategoryId)
        : [];
    return { parentCategoryId, subcategories };
}

const hasNumericValue = (value) =>
    value !== null && value !== undefined && value !== '' && Number.isFinite(Number(value));

export function isProductSoldOut(product) {
    if (typeof product?.soldOut === 'boolean') return product.soldOut;
    return hasNumericValue(product?.stockQuantity) && Number(product.stockQuantity) <= 0;
}

export function isOptionSoldOut(option) {
    if (typeof option?.soldOut === 'boolean') return option.soldOut;
    return hasNumericValue(option?.stockQuantity) && Number(option.stockQuantity) <= 0;
}

export function getDefaultFreeOption(options) {
    if (!Array.isArray(options) || options.length !== 1) return null;
    const [option] = options;
    if (
        option?.color !== 'DEFAULT' ||
        option?.size !== 'FREE' ||
        !hasNumericValue(option.stockQuantity) ||
        Number(option.stockQuantity) <= 0 ||
        isOptionSoldOut(option)
    )
        return null;
    return option;
}

export function withMockDefaultOption(product) {
    if (!product) return product;
    if (Array.isArray(product.options) && product.options.length > 0) return product;

    if (!hasNumericValue(product.stockQuantity)) {
        return { ...product, options: Array.isArray(product.options) ? product.options : [] };
    }

    const stockQuantity = Math.max(0, Number(product.stockQuantity));
    const soldOut = typeof product.soldOut === 'boolean' ? product.soldOut : stockQuantity === 0;
    return {
        ...product,
        soldOut,
        options: [
            {
                productOptionId: `mock-option-${product.productId}`,
                color: 'DEFAULT',
                size: 'FREE',
                stockQuantity,
                soldOut,
            },
        ],
    };
}

export const toggleId = (ids, id) =>
    ids.includes(id) ? ids.filter((x) => x !== id) : [...ids, id];
export const validAnswers = (answers, keys) =>
    keys.every((k) => answers[k] !== undefined && answers[k] !== null && answers[k] !== '');
