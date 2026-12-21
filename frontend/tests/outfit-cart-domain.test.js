import test from 'node:test';
import assert from 'node:assert/strict';

import {
    buildOutfitCartBatch,
    canSubmitOutfitCart,
    getAutoSelectedOutfitOption,
    isOutfitOptionPurchasable,
    isPurchasableOutfitProduct,
    selectedOutfitTotal,
    uniqueOutfitProducts,
} from '../src/api/outfit-cart-domain.js';

const shirt = {
    productId: 1,
    productName: '셔츠',
    status: 'ON_SALE',
    price: 39000,
    options: [
        { productOptionId: 10, color: 'DEFAULT', size: 'S', stockQuantity: 3, soldOut: false },
        { productOptionId: 11, color: 'DEFAULT', size: 'M', stockQuantity: 0, soldOut: true },
    ],
};

test('deduplicates outfit products by productId and keeps first API order', () => {
    assert.deepEqual(uniqueOutfitProducts([shirt, { ...shirt, productName: 'duplicate' }]), [
        shirt,
    ]);
});

test('checks current sale and option availability, including shoe sizes as strings', () => {
    assert.equal(isPurchasableOutfitProduct(shirt), true);
    assert.equal(isPurchasableOutfitProduct({ ...shirt, status: 'OFF_SALE' }), false);
    assert.equal(isOutfitOptionPurchasable(shirt.options[1]), false);
    assert.equal(
        isOutfitOptionPurchasable({ productOptionId: 20, size: '230', stockQuantity: 2 }),
        true,
    );
});

test('automatically selects only a purchasable DEFAULT/FREE single option', () => {
    const free = {
        ...shirt,
        options: [
            {
                productOptionId: 12,
                color: 'DEFAULT',
                size: 'FREE',
                stockQuantity: 2,
                soldOut: false,
            },
        ],
    };
    assert.equal(getAutoSelectedOutfitOption(free).productOptionId, 12);
    assert.equal(getAutoSelectedOutfitOption(shirt), null);
    assert.equal(
        getAutoSelectedOutfitOption({
            ...free,
            options: [{ ...free.options[0], stockQuantity: 0 }],
        }),
        null,
    );
});

test('batch body contains one selected available option per selected product, quantity one', () => {
    const pants = {
        ...shirt,
        productId: 2,
        price: 59000,
        options: [{ productOptionId: 22, color: 'DEFAULT', size: 'L', stockQuantity: 4 }],
    };
    const items = buildOutfitCartBatch([1, 2], { 1: 10, 2: 22 }, [shirt, pants]);
    assert.deepEqual(items, [
        { productOptionId: 10, quantity: 1 },
        { productOptionId: 22, quantity: 1 },
    ]);
    assert.equal(selectedOutfitTotal([1, 2], [shirt, pants]), 98000);
    assert.deepEqual(buildOutfitCartBatch([1], { 1: 11 }, [shirt]), []);
});

test('checked purchasable products contribute to estimated total before any size is selected', () => {
    const pants = {
        ...shirt,
        productId: 2,
        price: 59000,
        options: [{ productOptionId: 22, size: 'L', stockQuantity: 4 }],
    };
    const shoes = {
        ...shirt,
        productId: 3,
        price: 89000,
        options: [{ productOptionId: 30, size: '230', stockQuantity: 2 }],
    };
    const dress = {
        ...shirt,
        productId: 4,
        price: 49000,
        options: [{ productOptionId: 40, size: 'S', stockQuantity: 3 }],
    };
    const products = [shirt, pants, shoes, dress];

    assert.equal(selectedOutfitTotal([1, 2, 3, 4], products), 236000);
    assert.equal(
        canSubmitOutfitCart([1, 2, 3, 4], { 3: 30 }, products),
        false,
        '일부 상품만 사이즈를 골라도 전체 등록은 비활성화되어야 함',
    );
    assert.equal(selectedOutfitTotal([1, 2, 3, 4], products), 236000);
    assert.equal(selectedOutfitTotal([1, 3], products), 128000);
});

test('estimated total excludes sold-out, off-sale, and optionless products', () => {
    const soldOut = {
        ...shirt,
        productId: 2,
        price: 59000,
        options: [{ productOptionId: 20, size: 'M', stockQuantity: 0, soldOut: true }],
    };
    const offSale = { ...shirt, productId: 3, price: 89000, status: 'OFF_SALE' };
    const noOptions = { ...shirt, productId: 4, price: 49000, options: [] };

    assert.equal(selectedOutfitTotal([1, 2, 3, 4], [shirt, soldOut, offSale, noOptions]), 39000);
    assert.equal(
        selectedOutfitTotal([1, 99], [shirt]),
        39000,
        '조회 실패 상품은 가격 합계에서 제외',
    );
});

test('batch registration still requires a purchasable option for every checked product', () => {
    const pants = {
        ...shirt,
        productId: 2,
        price: 59000,
        options: [{ productOptionId: 22, size: 'L', stockQuantity: 4 }],
    };
    const products = [shirt, pants];

    assert.equal(canSubmitOutfitCart([], {}, products), false);
    assert.equal(canSubmitOutfitCart([1, 2], { 1: 10 }, products), false);
    assert.equal(canSubmitOutfitCart([1, 2], { 1: 10, 2: 22 }, products), true);
    assert.equal(
        canSubmitOutfitCart([1, 2], { 1: 10, 2: 22 }, products, { submitting: true }),
        false,
    );
});

test('changing a selected size leaves the checked product total unchanged', () => {
    const multiSizeShirt = {
        ...shirt,
        options: [
            ...shirt.options,
            { productOptionId: 12, color: 'DEFAULT', size: 'L', stockQuantity: 2, soldOut: false },
        ],
    };
    const products = [multiSizeShirt];
    const totalWithoutSize = selectedOutfitTotal([1], products);

    assert.equal(canSubmitOutfitCart([1], { 1: 10 }, products), true);
    assert.equal(selectedOutfitTotal([1], products), totalWithoutSize);
    assert.equal(canSubmitOutfitCart([1], { 1: 12 }, products), true);
    assert.equal(selectedOutfitTotal([1], products), totalWithoutSize);
});
