<script setup>
import { computed, nextTick, onActivated, onDeactivated, onUnmounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useShop } from '../store.js';
import { api } from '../api/index.js';
import { getCatalogCategories } from '../api/domain.js';
import {
    CATALOG_CACHE_REFRESH_AGE_MS,
    CATALOG_PAGE_SIZE,
    createCatalogPagination,
    getCatalogFilterKey,
    getCatalogFilters,
} from '../catalog-pagination.js';
import { registerCatalogActivation } from '../catalog-navigation.js';
import PageHead from '../components/PageHead.vue';
import ProductCard from '../components/ProductCard.vue';

defineOptions({ name: 'Catalog' });

const s = useShop();
const route = useRoute();
const router = useRouter();
const q = ref('');
const sentinel = ref(null);
const catalogCategories = computed(() =>
    getCatalogCategories(s.categories, route.query.categoryId),
);
const filters = computed(() => getCatalogFilters(route.query));
const filterKey = computed(() => getCatalogFilterKey(filters.value));
const pagination = createCatalogPagination(api.productsPage, CATALOG_PAGE_SIZE);
const state = pagination.state;
const observerSupported = typeof IntersectionObserver !== 'undefined';

let observer;
let activationCount = 0;
let filterResetVersion = 0;
let activatedFilterResetVersion = 0;
let hasInitializedCatalog = false;
let cancelCatalogActivation;
let restoreFrame = null;
let removeRestoreScrollListener;

const catalogFilterKey = computed(() =>
    route.path === '/products' ? getCatalogFilterKey(filters.value) : null,
);

watch(
    catalogFilterKey,
    (key) => {
        if (key === null) return;
        q.value = filters.value.q;
        if (hasInitializedCatalog && getCatalogFilterKey(state.filters) === key) return;
        filterResetVersion += 1;
        hasInitializedCatalog = true;
        pagination.reset(filters.value);
    },
    { immediate: true },
);

async function observeSentinel() {
    await nextTick();
    observer?.disconnect();
    if (!observerSupported || !sentinel.value) return;

    observer = new IntersectionObserver(
        (entries) => {
            if (entries.some((entry) => entry.isIntersecting)) void pagination.loadNext();
        },
        { root: null, rootMargin: '0px 0px 400px 0px', threshold: 0 },
    );
    observer.observe(sentinel.value);
}

function cancelScrollRestoreWait() {
    if (restoreFrame !== null) {
        cancelAnimationFrame(restoreFrame);
        restoreFrame = null;
    }
    removeRestoreScrollListener?.();
    removeRestoreScrollListener = null;
}

function resumeObserverAfterScrollRestore(position) {
    cancelScrollRestoreWait();
    const targetY = Number(position.top) || 0;
    if (Math.abs(window.scrollY - targetY) <= 1) {
        void observeSentinel();
        return;
    }

    const resume = () => {
        cancelScrollRestoreWait();
        void observeSentinel();
    };
    removeRestoreScrollListener = () => window.removeEventListener('scroll', resume);
    window.addEventListener('scroll', resume, { passive: true });
    restoreFrame = requestAnimationFrame(() => {
        restoreFrame = null;
        if (Math.abs(window.scrollY - targetY) <= 1) resume();
    });
}

onActivated(() => {
    observer?.disconnect();
    if (activationCount++ === 0) {
        activatedFilterResetVersion = filterResetVersion;
        void observeSentinel();
        return;
    }

    cancelCatalogActivation?.();
    cancelCatalogActivation = registerCatalogActivation(async (previousPosition) => {
        cancelCatalogActivation = null;
        const filtersChangedWhileInactive = filterResetVersion !== activatedFilterResetVersion;
        activatedFilterResetVersion = filterResetVersion;
        const sameFilters = getCatalogFilterKey(state.filters) === filterKey.value;

        if (!filtersChangedWhileInactive) {
            if (!previousPosition || !sameFilters || !state.currentPage) {
                await pagination.reset(filters.value);
            } else if (Date.now() - state.lastLoadedAt > CATALOG_CACHE_REFRESH_AGE_MS) {
                await pagination.refreshLoadedPages();
            }
        }

        if (previousPosition && sameFilters && state.currentPage) {
            resumeObserverAfterScrollRestore(previousPosition);
        } else {
            await observeSentinel();
        }
    });
});

onDeactivated(() => {
    observer?.disconnect();
    cancelCatalogActivation?.();
    cancelCatalogActivation = null;
    cancelScrollRestoreWait();
});
onUnmounted(() => {
    observer?.disconnect();
    cancelCatalogActivation?.();
    cancelScrollRestoreWait();
});

function set(key, value) {
    const query = { ...route.query };
    if (value === '' || value === null || value === undefined) delete query[key];
    else query[key] = String(value);
    void router.push({ path: '/products', query });
}
</script>

<template>
    <PageHead
        eyebrow="SHOP"
        title="All products"
        subtitle="나에게 어울리는 아이템을 발견해 보세요."
    />
    <div class="catalog-tools">
        <div v-if="catalogCategories.subcategories.length" class="tabs">
            <button
                class="tab"
                :class="{
                    active: catalogCategories.parentCategoryId === Number(route.query.categoryId),
                }"
                @click="set('categoryId', catalogCategories.parentCategoryId)"
            >
                전체</button
            ><button
                v-for="category in catalogCategories.subcategories"
                :key="category.categoryId"
                class="tab"
                :class="{ active: String(category.categoryId) === route.query.categoryId }"
                @click="set('categoryId', category.categoryId)"
            >
                {{ category.categoryName }}
            </button>
        </div>
        <span v-if="!state.initialLoading && !state.initialError" class="result-count"
            >{{ state.totalElements }} ITEMS</span
        >
    </div>
    <form class="catalog-search-row" @submit.prevent="set('q', q)">
        <div class="catalog-inline-search">
            <input v-model="q" placeholder="상품명 검색" aria-label="상품명 검색" /><button
                class="text-button"
            >
                검색
            </button>
        </div>
    </form>
    <div class="catalog-filter-row">
        <div class="tabs">
            <button
                class="tab"
                :class="{ active: !route.query.styleId }"
                @click="set('styleId', '')"
            >
                모든 스타일</button
            ><button
                v-for="style in s.styles"
                :key="style.styleId"
                class="tab"
                :class="{ active: String(style.styleId) === route.query.styleId }"
                @click="set('styleId', style.styleId)"
            >
                {{ style.styleName }}
            </button>
        </div>
        <select
            aria-label="정렬"
            :value="route.query.sort || 'new'"
            @change="set('sort', $event.target.value)"
        >
            <option value="new">최신순</option>
            <option value="low">낮은 가격순</option>
            <option value="high">높은 가격순</option>
        </select>
    </div>

    <div v-if="state.initialLoading" class="loading" role="status" aria-live="polite">
        <span class="spinner" />
        <p>상품을 불러오는 중</p>
    </div>
    <div v-else-if="state.initialError" class="empty-state" role="alert">
        <p>{{ state.initialError }}</p>
        <button class="btn" @click="pagination.retryInitial()">다시 시도</button>
    </div>
    <div v-else-if="!state.items.length" class="empty-state">
        <h2>검색 결과가 없어요.</h2>
        <RouterLink class="btn" to="/products">필터 초기화</RouterLink>
    </div>
    <div v-else class="product-grid">
        <ProductCard v-for="product in state.items" :key="product.productId" :product="product" />
    </div>

    <div v-if="state.refreshing" class="catalog-page-status" role="status" aria-live="polite">
        상품 정보를 새로고침하고 있어요.
    </div>
    <div v-if="state.refreshError" class="catalog-page-status" role="alert">
        <span>{{ state.refreshError }}</span>
        <button class="text-button" @click="pagination.refreshLoadedPages()">다시 시도</button>
    </div>
    <div v-if="state.loadingMore" class="catalog-page-status" role="status" aria-live="polite">
        <span class="spinner" aria-hidden="true" />
        <span>상품을 더 불러오는 중</span>
    </div>
    <div v-if="state.loadMoreError" class="catalog-page-status" role="alert">
        <span>{{ state.loadMoreError }}</span>
        <button class="text-button" @click="pagination.loadNext({ retry: true })">다시 시도</button>
    </div>
    <div
        v-if="!observerSupported && state.hasNext && !state.loadMoreError"
        class="catalog-page-status"
    >
        <button class="btn" :disabled="state.loadingMore" @click="pagination.loadNext()">
            더 보기
        </button>
    </div>
    <div v-if="!state.hasNext && state.items.length" class="catalog-end" role="status">
        모든 상품을 확인했습니다.
    </div>
    <div ref="sentinel" class="catalog-infinite-sentinel" aria-hidden="true" />
</template>
