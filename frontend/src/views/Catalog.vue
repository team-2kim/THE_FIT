<script setup>
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useShop } from '../store.js';
import { api } from '../api/index.js';
import { getCatalogCategories } from '../api/domain.js';
import PageHead from '../components/PageHead.vue';
import ProductCard from '../components/ProductCard.vue';
const s = useShop(),
    route = useRoute(),
    router = useRouter(),
    items = ref([]),
    loading = ref(false),
    error = ref(''),
    q = ref('');
const catalogCategories = computed(() =>
    getCatalogCategories(s.categories, route.query.categoryId),
);
let seq = 0;
async function load() {
    let n = ++seq;
    loading.value = true;
    error.value = '';
    q.value = String(route.query.q || '');
    try {
        const data = await api.products(route.query);
        if (n === seq) items.value = data;
    } catch (e) {
        if (n === seq) error.value = e.message;
    } finally {
        if (n === seq) loading.value = false;
    }
}
watch(() => route.query, load, { immediate: true });
function set(k, v) {
    router.push({ query: { ...route.query, [k]: v || undefined } });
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
                v-for="c in catalogCategories.subcategories"
                :key="c.categoryId"
                class="tab"
                :class="{ active: String(c.categoryId) === route.query.categoryId }"
                @click="set('categoryId', c.categoryId)"
            >
                {{ c.categoryName }}
            </button>
        </div>
        <span class="result-count">{{ items.length }} ITEMS</span>
    </div>
    <form class="catalog-search-row" @submit.prevent="set('q', q)">
        <div class="catalog-inline-search">
            <input v-model="q" placeholder="상품명 검색" /><button class="text-button">검색</button>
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
                v-for="st in s.styles"
                :key="st.styleId"
                class="tab"
                :class="{ active: String(st.styleId) === route.query.styleId }"
                @click="set('styleId', st.styleId)"
            >
                {{ st.styleName }}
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
    <div v-if="loading" class="loading"><span class="spinner" /></div>
    <div v-else-if="error" class="empty-state">
        <p>{{ error }}</p>
        <button class="btn" @click="load">다시 시도</button>
    </div>
    <div v-else-if="!items.length" class="empty-state">
        <h2>검색 결과가 없어요.</h2>
        <RouterLink class="btn" to="/products">필터 초기화</RouterLink>
    </div>
    <div v-else class="product-grid">
        <ProductCard v-for="p in items" :key="p.productId" :product="p" />
    </div>
</template>
