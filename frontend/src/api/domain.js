export function filterProducts(items, { categoryId, styleId, q = '', sort = 'new' } = {}) {
    const result = items.filter(
        (p) =>
            p.status === 'ON_SALE' &&
            (!categoryId || p.categoryId === Number(categoryId)) &&
            (!styleId || p.styleId === Number(styleId)) &&
            p.productName.toLowerCase().includes(q.trim().toLowerCase()),
    );
    return result.sort((a, b) =>
        sort === 'low'
            ? a.price - b.price
            : sort === 'high'
              ? b.price - a.price
              : b.productId - a.productId,
    );
}
export function getCatalogCategories(categories, categoryId) {
    const selected = categories.find((category) => category.categoryId === Number(categoryId));
    const parentCategoryId = selected?.parentCategoryId ?? selected?.categoryId;
    const subcategories = parentCategoryId
        ? categories.filter((category) => category.parentCategoryId === parentCategoryId)
        : [];
    return { parentCategoryId, subcategories };
}
export const toggleId = (ids, id) =>
    ids.includes(id) ? ids.filter((x) => x !== id) : [...ids, id];
export const validAnswers = (answers, keys) =>
    keys.every((k) => answers[k] !== undefined && answers[k] !== null && answers[k] !== '');
