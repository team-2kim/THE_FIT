import test from 'node:test';
import assert from 'node:assert/strict';
import {
    fittingSelectionError,
    toggleFittingProduct,
    updateFittingProductSelection,
} from '../src/api/fitting-domain.js';

const categories = [
    { categoryId: 1, categoryCode: 'T_SHIRT' },
    { categoryId: 2, categoryCode: 'SLACKS' },
    { categoryId: 3, categoryCode: 'COAT' },
    { categoryId: 4, categoryCode: 'DRESS' },
    { categoryId: 5, categoryCode: 'SNEAKERS' },
    { categoryId: 6, categoryCode: 'BAG' },
];
const product = (productId, categoryId) => ({ productId, categoryId });

test('단일 상품 및 최대 네 카테고리 조합 허용', () => {
    assert.equal(fittingSelectionError([product(1, 1)], categories), null);
    assert.equal(
        fittingSelectionError(
            [product(1, 1), product(2, 2), product(3, 3), product(4, 5)],
            categories,
        ),
        null,
    );
});

test('원피스는 아우터 및 신발과 조합할 수 있다', () => {
    assert.equal(
        fittingSelectionError([product(1, 4), product(2, 3), product(3, 5)], categories),
        null,
    );
});

test('같은 착용 부위 상품을 새 상품으로 바꾸고 다른 선택은 유지한다', () => {
    const selected = [product(1, 1), product(2, 2), product(3, 3)];
    const replacement = updateFittingProductSelection(selected, product(4, 1), categories);
    assert.deepEqual(
        replacement.selected.map((item) => item.productId),
        [4, 2, 3],
    );
    assert.equal(replacement.replacedProduct.productId, 1);
    assert.deepEqual(
        toggleFittingProduct([product(1, 1), product(2, 2)], product(3, 2), categories).map(
            (item) => item.productId,
        ),
        [1, 3],
    );
});

test('같은 상품을 다시 선택하면 해제하고 원피스 조합 제한은 유지한다', () => {
    const same = updateFittingProductSelection([product(1, 1)], product(1, 1), categories);
    assert.deepEqual(same.selected, []);
    assert.equal(same.toggledOff, true);
    assert.equal(
        fittingSelectionError([product(1, 4), product(2, 1)], categories),
        'DRESS_CONFLICT',
    );
    assert.equal(
        fittingSelectionError([product(1, 4), product(2, 2)], categories),
        'DRESS_CONFLICT',
    );
});

test('지원하지 않는 분류, 빈 조합, 다섯 상품을 거부한다', () => {
    assert.equal(fittingSelectionError([], categories), 'SELECT_AT_LEAST_ONE_PRODUCT');
    assert.equal(fittingSelectionError([product(1, 6)], categories), 'UNSUPPORTED_CATEGORY');
    assert.equal(
        fittingSelectionError(
            Array.from({ length: 5 }, (_, i) => product(i + 1, i + 1)),
            categories,
        ),
        'TOO_MANY_PRODUCTS',
    );
});

test('상품 선택은 클릭 순서를 보존하고 같은 상품은 해제한다', () => {
    const first = product(1, 1);
    const next = toggleFittingProduct([], first, categories);
    assert.deepEqual(toggleFittingProduct(next, first, categories), []);
    assert.deepEqual(
        toggleFittingProduct(next, product(2, 2), categories).map((x) => x.productId),
        [1, 2],
    );
});
