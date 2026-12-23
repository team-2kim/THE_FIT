const GARMENT_CATEGORY_BY_CODE = {
    TOP: 'TOP',
    T_SHIRT: 'TOP',
    SHIRT_BLOUSE: 'TOP',
    KNIT_SWEATER: 'TOP',
    SWEATSHIRT_HOODIE: 'TOP',
    OUTER: 'OUTER',
    JACKET_JUMPER: 'OUTER',
    COAT: 'OUTER',
    PADDED_OUTER: 'OUTER',
    CARDIGAN: 'OUTER',
    BOTTOM: 'BOTTOM',
    DENIM: 'BOTTOM',
    SLACKS: 'BOTTOM',
    COTTON_PANTS: 'BOTTOM',
    TRAINING_PANTS: 'BOTTOM',
    SHORTS: 'BOTTOM',
    SKIRT: 'BOTTOM',
    DRESS: 'DRESS',
    SHOES: 'SHOES',
    SNEAKERS: 'SHOES',
    DRESS_SHOES_LOAFERS: 'SHOES',
    BOOTS: 'SHOES',
    SANDALS_SLIPPERS: 'SHOES',
};

export function garmentCategoryFor(product, categories) {
    const category = categories.find((item) => item.categoryId === product.categoryId);
    return GARMENT_CATEGORY_BY_CODE[category?.categoryCode?.toUpperCase()] || null;
}

export function fittingSelectionError(products, categories) {
    if (!products.length) return 'SELECT_AT_LEAST_ONE_PRODUCT';
    if (products.length > 4) return 'TOO_MANY_PRODUCTS';
    const garmentCategories = products.map((product) => garmentCategoryFor(product, categories));
    if (garmentCategories.some((category) => !category)) return 'UNSUPPORTED_CATEGORY';
    if (new Set(garmentCategories).size !== garmentCategories.length) return 'DUPLICATE_CATEGORY';
    if (
        garmentCategories.includes('DRESS') &&
        garmentCategories.some((c) => ['TOP', 'BOTTOM'].includes(c))
    ) {
        return 'DRESS_CONFLICT';
    }
    return null;
}

export function updateFittingProductSelection(selected, product, categories) {
    const selectedIndex = selected.findIndex(
        (item) => String(item.productId) === String(product.productId),
    );
    if (selectedIndex >= 0) {
        return {
            selected: selected.filter((_, index) => index !== selectedIndex),
            replacedProduct: null,
            toggledOff: true,
        };
    }

    const garmentCategory = garmentCategoryFor(product, categories);
    const replacementIndex = selected.findIndex(
        (item) => garmentCategoryFor(item, categories) === garmentCategory,
    );
    const replacedProduct = replacementIndex >= 0 ? selected[replacementIndex] : null;
    const next = [...selected];
    if (replacementIndex >= 0) next[replacementIndex] = product;
    else next.push(product);
    const error = fittingSelectionError(next, categories);
    if (error) throw new Error(error);
    return { selected: next, replacedProduct, toggledOff: false };
}

export function toggleFittingProduct(selected, product, categories) {
    return updateFittingProductSelection(selected, product, categories).selected;
}
