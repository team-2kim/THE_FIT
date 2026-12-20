import test from 'node:test';
import assert from 'node:assert/strict';
import { filterProducts, getCatalogCategories, toggleId, validAnswers } from '../src/api/domain.js';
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
