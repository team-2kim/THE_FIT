import test from 'node:test';
import assert from 'node:assert/strict';
import {
    appendUniqueProducts,
    buildProductsPagePath,
    createCatalogPagination,
    getCatalogFilterKey,
    getCatalogFilters,
} from '../src/catalog-pagination.js';
import { registerCatalogActivation, resolveCatalogActivation } from '../src/catalog-navigation.js';
import { mock } from '../src/api/mock.js';

const product = (productId) => ({ productId, productName: `상품 ${productId}` });
const page = (pageNumber, items, totalElements, totalPages) => ({
    items,
    page: pageNumber,
    size: 24,
    totalElements,
    totalPages,
    hasNext: pageNumber < totalPages,
});

test('catalog starts at 24 items and appends the next page until the last page', async () => {
    const calls = [];
    const pagination = createCatalogPagination(async (params) => {
        calls.push(params);
        return params.page === 1
            ? page(
                  1,
                  Array.from({ length: 24 }, (_, index) => product(index + 1)),
                  25,
                  2,
              )
            : page(2, [product(25)], 25, 2);
    });

    await pagination.reset({ categoryId: '1', sort: 'new' });
    assert.equal(calls[0].page, 1);
    assert.equal(calls[0].size, 24);
    assert.equal(pagination.state.items.length, 24);
    assert.equal(pagination.state.totalElements, 25);
    assert.equal(pagination.state.hasNext, true);

    await pagination.loadNext();
    assert.equal(calls[1].page, 2);
    assert.equal(pagination.state.items.length, 25);
    assert.equal(pagination.state.currentPage, 2);
    assert.equal(pagination.state.hasNext, false);
    await pagination.loadNext();
    assert.equal(calls.length, 2);
});

test('duplicate product IDs are removed without changing the original order', () => {
    assert.deepEqual(
        appendUniqueProducts([product(1), product(2)], [product(2), product(3)]).map(
            (item) => item.productId,
        ),
        [1, 2, 3],
    );
});

test('overlapping observer callbacks issue one request for the next page', async () => {
    let releasePage;
    const calls = [];
    const pagination = createCatalogPagination(async ({ page: pageNumber }) => {
        calls.push(pageNumber);
        if (pageNumber === 2) {
            return new Promise((resolve) => {
                releasePage = () => resolve(page(2, [product(2)], 2, 2));
            });
        }
        return page(1, [product(1)], 2, 2);
    });

    await pagination.reset();
    const firstNextRequest = pagination.loadNext();
    const duplicateNextRequest = pagination.loadNext();
    assert.deepEqual(calls, [1, 2]);
    releasePage();
    await Promise.all([firstNextRequest, duplicateNextRequest]);
    assert.equal(pagination.state.items.length, 2);
});

test('failed page stays current and retry requests the same page', async () => {
    const calls = [];
    let failNextPage = true;
    const pagination = createCatalogPagination(async ({ page: pageNumber }) => {
        calls.push(pageNumber);
        if (pageNumber === 2 && failNextPage) {
            failNextPage = false;
            throw new Error('네트워크 오류');
        }
        return page(pageNumber, [product(pageNumber)], 2, 2);
    });

    await pagination.reset();
    await pagination.loadNext();
    assert.deepEqual(calls, [1, 2]);
    assert.equal(pagination.state.currentPage, 1);
    assert.equal(pagination.state.items.length, 1);
    assert.equal(pagination.state.loadMoreError, '네트워크 오류');
    assert.equal(await pagination.loadNext(), false);

    await pagination.loadNext({ retry: true });
    assert.deepEqual(calls, [1, 2, 2]);
    assert.equal(pagination.state.currentPage, 2);
    assert.equal(pagination.state.loadMoreError, '');
});

test('a stale page response from old filters cannot replace the current list or loading state', async () => {
    let finishOldRequest;
    const pagination = createCatalogPagination(async ({ q }) => {
        if (q === 'old') {
            return new Promise((resolve) => {
                finishOldRequest = () => resolve(page(1, [product(1)], 1, 1));
            });
        }
        return page(1, [product(2)], 1, 1);
    });

    const oldRequest = pagination.reset({ q: 'old' });
    const newRequest = pagination.reset({ q: 'new' });
    await newRequest;
    finishOldRequest();
    await oldRequest;

    assert.deepEqual(
        pagination.state.items.map((item) => item.productId),
        [2],
    );
    assert.equal(pagination.state.filters.q, 'new');
    assert.equal(pagination.state.initialLoading, false);
});

test('refresh reloads only pages already seen and keeps their order', async () => {
    const calls = [];
    const pagination = createCatalogPagination(async ({ page: pageNumber }) => {
        calls.push(pageNumber);
        return page(pageNumber, [product(pageNumber)], 3, 3);
    });

    await pagination.reset();
    await pagination.loadNext();
    calls.length = 0;
    await pagination.refreshLoadedPages();

    assert.deepEqual(calls, [1, 2]);
    assert.deepEqual(
        pagination.state.items.map((item) => item.productId),
        [1, 2],
    );
    assert.equal(pagination.state.currentPage, 2);
    assert.equal(pagination.state.hasNext, true);
});

test('filter key ignores unrelated query values and normalizes defaults', () => {
    const first = getCatalogFilters({ q: ' 셔츠 ', categoryId: '2' });
    const second = getCatalogFilters({ q: '셔츠', categoryId: '2', sort: 'new', tracking: 'x' });
    assert.equal(getCatalogFilterKey(first), getCatalogFilterKey(second));
});

test('page API path encodes the search term and omits empty filters', () => {
    const path = buildProductsPagePath({ q: '여름 셔츠', page: 1, size: 24, styleId: '' });
    assert.equal(path, '/products/page?q=%EC%97%AC%EB%A6%84+%EC%85%94%EC%B8%A0&page=1&size=24');
});

test('catalog activation waits for router scroll restoration and prepares the retained view first', async () => {
    let receivedPosition;
    let finishPreparation;
    let prepared = false;
    const cancel = registerCatalogActivation(async (position) => {
        receivedPosition = position;
        await new Promise((resolve) => {
            finishPreparation = resolve;
        });
        prepared = true;
    });

    let navigationFinished = false;
    const navigation = resolveCatalogActivation({ top: 14781.5, left: 0 }).then(() => {
        navigationFinished = true;
    });

    assert.deepEqual(receivedPosition, { top: 14781.5, left: 0 });
    assert.equal(navigationFinished, false);
    finishPreparation();
    await navigation;
    assert.equal(prepared, true);
    assert.equal(navigationFinished, true);
    assert.equal(await resolveCatalogActivation({ top: 0 }), false);
    cancel();
});

test('normal catalog re-entry resolves without a saved browser position', async () => {
    let receivedPosition = 'pending';
    registerCatalogActivation((position) => {
        receivedPosition = position;
    });

    assert.equal(await resolveCatalogActivation(null), true);
    assert.equal(receivedPosition, null);
});

test('cancelled catalog activation is not invoked by a later router scroll', async () => {
    let invoked = false;
    const cancel = registerCatalogActivation(() => {
        invoked = true;
    });
    cancel();

    assert.equal(await resolveCatalogActivation({ top: 100 }), false);
    assert.equal(invoked, false);
});

test('Mock page API returns page metadata and matching filter results', async () => {
    const all = await mock.productsPage({ page: 1, size: 6, sort: 'low' });
    const next = await mock.productsPage({ page: 2, size: 6, sort: 'low' });
    assert.equal(all.items.length, 6);
    assert.ok(all.totalElements >= all.items.length);
    assert.equal(all.hasNext, all.totalPages > 1);
    assert.equal(next.page, 2);
    assert.equal(next.totalElements, all.totalElements);
    assert.equal(next.items.length, Math.min(6, Math.max(0, next.totalElements - 6)));
    assert.equal(
        new Set([...all.items, ...next.items].map((item) => item.productId)).size,
        Math.min(12, all.totalElements),
    );
    await assert.rejects(mock.productsPage({ page: 1, size: 101 }), /페이지 크기/);
});

test('Mock page API applies search and primary-category filters consistently', async () => {
    const products = await mock.products();
    const categories = await mock.categories();
    const primary = categories.find((category) => !category.parentCategoryId);
    const childIds = categories
        .filter((category) => category.parentCategoryId === primary.categoryId)
        .map((category) => category.categoryId);
    const categoryResult = await mock.productsPage({ categoryId: primary.categoryId, size: 100 });
    assert.ok(
        categoryResult.items.every(
            (item) => item.categoryId === primary.categoryId || childIds.includes(item.categoryId),
        ),
    );

    const phrase = products[0].productName.slice(0, 2);
    const searchResult = await mock.productsPage({ q: phrase, size: 100 });
    assert.ok(searchResult.items.length > 0);
    assert.ok(searchResult.items.every((item) => item.productName.includes(phrase)));

    const empty = await mock.productsPage({ q: `no-match-${Date.now()}`, size: 24 });
    assert.deepEqual(empty.items, []);
    assert.equal(empty.totalElements, 0);
    assert.equal(empty.totalPages, 0);
    assert.equal(empty.hasNext, false);
});
