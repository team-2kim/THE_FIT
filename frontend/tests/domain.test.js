import test from 'node:test';
import assert from 'node:assert/strict';
import {
    filterProducts,
    getCatalogCategories,
    getDefaultFreeOption,
    isOptionSoldOut,
    isProductSoldOut,
    toggleId,
    validAnswers,
    withMockDefaultOption,
} from '../src/api/domain.js';
test('off sale excluded and category filter applied', () =>
    assert.deepEqual(
        filterProducts(
            [
                { productId: 1, categoryId: 2, status: 'ON_SALE', productName: 'A' },
                { productId: 2, categoryId: 2, status: 'OFF_SALE', productName: 'B' },
            ],
            { categoryId: 2 },
        ).map((p) => p.productId),
        [1],
    ));
test('wishlist toggles without duplicates', () =>
    assert.deepEqual(toggleId(toggleId([], 1), 1), []));
test('all seven answers required', () => {
    assert.equal(validAnswers({ a: 1 }, ['a', 'b']), false);
    assert.equal(validAnswers({ a: 1, b: 2 }, ['a', 'b']), true);
});

const categories = [
    { categoryId: 1, parentCategoryId: null },
    { categoryId: 2, parentCategoryId: null },
    { categoryId: 6, parentCategoryId: 1 },
    { categoryId: 7, parentCategoryId: 1 },
    { categoryId: 8, parentCategoryId: 2 },
];

test('catalog shows only the children of the selected primary category', () => {
    assert.deepEqual(getCatalogCategories(categories, '1'), {
        parentCategoryId: 1,
        subcategories: [categories[2], categories[3]],
    });
    assert.deepEqual(getCatalogCategories(categories, '2'), {
        parentCategoryId: 2,
        subcategories: [categories[4]],
    });
});

test('catalog retains sibling categories when a secondary category is selected', () => {
    assert.deepEqual(getCatalogCategories(categories, '6'), getCatalogCategories(categories, '1'));
});

test('catalog shows no secondary categories without a valid category selection', () => {
    for (const id of [undefined, '', '999']) {
        assert.deepEqual(getCatalogCategories(categories, id), {
            parentCategoryId: undefined,
            subcategories: [],
        });
    }
});

test('product sold-out state prefers the API field and falls back to available stock', () => {
    assert.equal(isProductSoldOut({ soldOut: true, stockQuantity: 12 }), true);
    assert.equal(isProductSoldOut({ soldOut: false, stockQuantity: 0 }), false);
    assert.equal(isProductSoldOut({ stockQuantity: 0 }), true);
    assert.equal(isProductSoldOut({ stockQuantity: 4 }), false);
    assert.equal(isProductSoldOut({}), false);
});

test('option sold-out state uses stock only when the API field is absent', () => {
    assert.equal(isOptionSoldOut({ soldOut: true, stockQuantity: 8 }), true);
    assert.equal(isOptionSoldOut({ soldOut: false, stockQuantity: 0 }), false);
    assert.equal(isOptionSoldOut({ stockQuantity: 0 }), true);
    assert.equal(isOptionSoldOut({}), false);
});

test('only one purchasable DEFAULT/FREE option is auto-selected', () => {
    const option = {
        productOptionId: 51,
        color: 'DEFAULT',
        size: 'FREE',
        stockQuantity: 3,
        soldOut: false,
    };

    assert.equal(getDefaultFreeOption([option]), option);
    assert.equal(getDefaultFreeOption([{ ...option, stockQuantity: 0 }]), null);
    assert.equal(getDefaultFreeOption([{ ...option, size: 'S' }]), null);
    assert.equal(getDefaultFreeOption([option, { ...option, productOptionId: 52 }]), null);
    assert.equal(getDefaultFreeOption([]), null);
});

test('legacy Mock detail receives one FREE option to retain preview cart behavior', () => {
    const product = { productId: 7, stockQuantity: 5, status: 'ON_SALE' };
    const detail = withMockDefaultOption(product);

    assert.notEqual(detail, product);
    assert.equal(detail.options.length, 1);
    assert.equal(detail.options[0].productOptionId, 'mock-option-7');
    assert.equal(detail.options[0].color, 'DEFAULT');
    assert.equal(detail.options[0].size, 'FREE');
    assert.equal(detail.options[0].stockQuantity, 5);
    assert.equal(detail.options[0].soldOut, false);
    assert.equal(detail.soldOut, false);
});

test('legacy Mock sold-out product receives a disabled FREE option', () => {
    const detail = withMockDefaultOption({ productId: 8, stockQuantity: 0 });

    assert.equal(detail.soldOut, true);
    assert.equal(detail.options[0].soldOut, true);
});

test('Mock option compatibility does not infer sold-out when inventory is missing', () => {
    const detail = withMockDefaultOption({ productId: 9 });

    assert.deepEqual(detail.options, []);
    assert.equal(isProductSoldOut(detail), false);
});

test('existing real options and footwear size strings are preserved', () => {
    const options = [
        { productOptionId: 1, color: 'DEFAULT', size: '230', stockQuantity: 2 },
        { productOptionId: 2, color: 'DEFAULT', size: '240', stockQuantity: 2 },
    ];
    const product = { productId: 10, stockQuantity: 4, options };

    assert.equal(withMockDefaultOption(product), product);
    assert.deepEqual(
        product.options.map((option) => option.size),
        ['230', '240'],
    );
    assert.equal(getDefaultFreeOption(options), null);
});
