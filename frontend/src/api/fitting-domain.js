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

export function toggleFittingProduct(selected, product, categories) {
    if (selected.some((item) => item.productId === product.productId)) {
        return selected.filter((item) => item.productId !== product.productId);
    }
    const next = [...selected, product];
    const error = fittingSelectionError(next, categories);
    if (error) throw new Error(error);
    return next;
}
