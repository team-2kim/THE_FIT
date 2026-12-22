import { reactive } from 'vue';

export const CATALOG_PAGE_SIZE = 24;
export const CATALOG_CACHE_REFRESH_AGE_MS = 25 * 60 * 1000;

export function buildProductsPagePath(filters = {}) {
    const params = new URLSearchParams(
        Object.entries(filters).filter(
            ([, value]) => value !== '' && value !== null && value !== undefined,
        ),
    );
    const query = params.toString();
    return '/products/page' + (query ? `?${query}` : '');
}

export function getCatalogFilters(query = {}) {
    const filters = {
        q: String(query.q || '').trim(),
        categoryId: query.categoryId || undefined,
        styleId: query.styleId || undefined,
        sort: query.sort || 'new',
    };
    return filters;
}

export function getCatalogFilterKey(filters) {
    return JSON.stringify({
        q: filters.q || '',
        categoryId: filters.categoryId || '',
        styleId: filters.styleId || '',
        sort: filters.sort || 'new',
    });
}

export function appendUniqueProducts(existing, incoming) {
    const seen = new Set(existing.map((product) => String(product.productId)));
    const result = [...existing];
    for (const product of incoming) {
        const id = product?.productId;
        if (id === null || id === undefined || !seen.has(String(id))) {
            result.push(product);
            if (id !== null && id !== undefined) seen.add(String(id));
        }
    }
    return result;
}

export function createCatalogPagination(fetchPage, pageSize = CATALOG_PAGE_SIZE) {
    const state = reactive({
        items: [],
        currentPage: 0,
        totalElements: 0,
        totalPages: 0,
        hasNext: false,
        initialLoading: false,
        loadingMore: false,
        refreshing: false,
        initialError: '',
        loadMoreError: '',
        refreshError: '',
        filters: {},
        lastLoadedAt: 0,
    });
    let requestVersion = 0;

    async function requestPage(page, version, mode) {
        if (mode === 'initial') {
            state.initialLoading = true;
            state.initialError = '';
        } else {
            state.loadingMore = mode === 'more';
            state.refreshing = mode === 'refresh';
            if (mode === 'more') state.loadMoreError = '';
            if (mode === 'refresh') state.refreshError = '';
        }

        try {
            const response = await fetchPage({ ...state.filters, page, size: pageSize });
            if (version !== requestVersion) return false;
            if (!Array.isArray(response?.items)) {
                throw new Error('상품 목록 응답을 확인할 수 없습니다.');
            }

            state.items =
                page === 1
                    ? appendUniqueProducts([], response.items)
                    : appendUniqueProducts(state.items, response.items);
            state.currentPage = page;
            state.totalElements = Number(response.totalElements) || 0;
            state.totalPages = Number(response.totalPages) || 0;
            state.hasNext =
                response.hasNext === true && response.items.length > 0 && page < state.totalPages;
            if (page === 1 || !state.lastLoadedAt) state.lastLoadedAt = Date.now();
            return true;
        } catch (error) {
            if (version !== requestVersion) return false;
            const message = error?.message || '상품을 불러오지 못했습니다.';
            if (mode === 'initial') state.initialError = message;
            else if (mode === 'more') state.loadMoreError = message;
            else state.refreshError = message;
            return false;
        } finally {
            if (version === requestVersion) {
                if (mode === 'initial') state.initialLoading = false;
                if (mode === 'more') state.loadingMore = false;
                if (mode === 'refresh') state.refreshing = false;
            }
        }
    }

    function reset(filters = {}) {
        requestVersion += 1;
        state.filters = { ...filters };
        state.items = [];
        state.currentPage = 0;
        state.totalElements = 0;
        state.totalPages = 0;
        state.hasNext = false;
        state.initialLoading = false;
        state.loadingMore = false;
        state.refreshing = false;
        state.initialError = '';
        state.loadMoreError = '';
        state.refreshError = '';
        state.lastLoadedAt = 0;
        return requestPage(1, requestVersion, 'initial');
    }

    function retryInitial() {
        return reset(state.filters);
    }

    function loadNext({ retry = false } = {}) {
        if (
            state.initialLoading ||
            state.loadingMore ||
            state.refreshing ||
            !state.hasNext ||
            (state.loadMoreError && !retry)
        ) {
            return Promise.resolve(false);
        }
        return requestPage(state.currentPage + 1, requestVersion, 'more');
    }

    async function refreshLoadedPages() {
        if (!state.currentPage) return reset(state.filters);
        requestVersion += 1;
        const version = requestVersion;
        const pageCount = state.currentPage;
        const filters = { ...state.filters };
        state.initialLoading = false;
        state.loadingMore = false;
        state.refreshing = true;
        state.refreshError = '';

        try {
            const pages = await Promise.all(
                Array.from({ length: pageCount }, (_, index) =>
                    fetchPage({ ...filters, page: index + 1, size: pageSize }),
                ),
            );
            if (version !== requestVersion) return false;
            if (pages.some((page) => !Array.isArray(page?.items))) {
                throw new Error('상품 목록 응답을 확인할 수 없습니다.');
            }

            state.items = pages.reduce(
                (items, page) => appendUniqueProducts(items, page.items),
                [],
            );
            const latest = pages.at(-1);
            state.totalElements = Number(latest?.totalElements) || 0;
            state.totalPages = Number(latest?.totalPages) || 0;
            state.currentPage = Math.min(pageCount, state.totalPages);
            state.hasNext = state.currentPage < state.totalPages && latest?.hasNext === true;
            state.lastLoadedAt = Date.now();
            return true;
        } catch (error) {
            if (version !== requestVersion) return false;
            state.refreshError = error?.message || '상품 목록을 새로고침하지 못했습니다.';
            return false;
        } finally {
            if (version === requestVersion) state.refreshing = false;
        }
    }

    return { state, reset, retryInitial, loadNext, refreshLoadedPages };
}
