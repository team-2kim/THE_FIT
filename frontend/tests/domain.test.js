import test from 'node:test';
import assert from 'node:assert/strict';
import { filterProducts, toggleId, validAnswers } from '../src/api/domain.js';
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
