import { getDefaultFreeOption, isOptionSoldOut, isProductSoldOut } from './domain.js';

export function uniqueOutfitProducts(products = []) {
    const seen = new Set();
    return products.filter((product) => {
        const id = product?.productId;
        if (id === null || id === undefined || seen.has(String(id))) return false;
        seen.add(String(id));
        return true;
    });
}

export function isPurchasableOutfitProduct(product) {
    const options = Array.isArray(product?.options) ? product.options : [];
    return (
        product?.status === 'ON_SALE' &&
        !isProductSoldOut(product) &&
        options.some(
            (option) =>
                !isOptionSoldOut(option) &&
                Number.isFinite(Number(option?.stockQuantity)) &&
                Number(option.stockQuantity) > 0,
        )
    );
}

export function getAutoSelectedOutfitOption(product) {
    if (!isPurchasableOutfitProduct(product)) return null;
    return getDefaultFreeOption(product.options);
}

export function buildOutfitCartBatch(selectedProductIds, selectedOptionIds, products) {
    const selected = new Set(selectedProductIds.map(String));
    return products
        .filter((product) => selected.has(String(product.productId)))
        .flatMap((product) => {
            const productOptionId = selectedOptionIds[String(product.productId)];
            const option = product.options?.find(
                (candidate) => String(candidate.productOptionId) === String(productOptionId),
            );
            return isPurchasableOutfitProduct(product) && isOutfitOptionPurchasable(option)
                ? [{ productOptionId, quantity: 1 }]
                : [];
        });
}

export function selectedOutfitTotal(selectedProductIds, products) {
    const selected = new Set(selectedProductIds.map(String));
    return products.reduce((total, product) => {
        const productId = String(product.productId);
        if (!selected.has(productId)) return total;
        if (!isPurchasableOutfitProduct(product)) return total;
        return total + Number(product.price || 0);
    }, 0);
}

export function canSubmitOutfitCart(
    selectedProductIds,
    selectedOptionIds,
    products,
    { submitting = false, submissionUnknown = false, isMock = false, maxItems = 20 } = {},
) {
    if (
        isMock ||
        submitting ||
        submissionUnknown ||
        selectedProductIds.length === 0 ||
        selectedProductIds.length > maxItems
    ) {
        return false;
    }

    const selected = new Set(selectedProductIds.map(String));
    const selectedProducts = products.filter((product) => selected.has(String(product.productId)));
    if (selectedProducts.length !== selected.size) return false;

    return selectedProducts.every((product) => {
        const optionId = selectedOptionIds[String(product.productId)];
        const option = product.options?.find(
            (candidate) => String(candidate.productOptionId) === String(optionId),
        );
        return isPurchasableOutfitProduct(product) && isOutfitOptionPurchasable(option);
    });
}

export function isOutfitOptionPurchasable(option) {
    const stock = Number(option?.stockQuantity);
    return !isOptionSoldOut(option) && Number.isFinite(stock) && stock > 0;
}
