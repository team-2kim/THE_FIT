import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { selectItem, makeResult, cartTotal } from '../src/api/preview-domain.js';
test('home banner leads directly to fitting', () =>
    assert.match(
        readFileSync(new URL('../src/views/Home.vue', import.meta.url), 'utf8'),
        /to="\/fitting"[^>]*>AI 피팅 시작/,
    ));
test('same category selection replaces previous item', () =>
    assert.deepEqual(
        selectItem([{ productId: 1, categoryId: 2 }], { productId: 3, categoryId: 2 }),
        [{ productId: 3, categoryId: 2 }],
    ));
test('sample result retains selected product snapshots and labels mock', () => {
    const p = { productId: 1 };
    const r = makeResult([p], '/original.jpg');
    p.productId = 2;
    assert.equal(r.items[0].productId, 1);
    assert.equal(r.mock, true);
});
test('cart sum excludes unselected lines', () =>
    assert.equal(
        cartTotal([
            { price: 100, qty: 2, checked: true },
            { price: 300, qty: 1, checked: false },
        ]),
        200,
    ));
