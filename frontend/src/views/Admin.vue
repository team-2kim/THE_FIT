<script setup>
import { ref, computed, onMounted } from 'vue';
import { api, isMock } from '../api/index.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
const s = useShop(),
    items = ref([]),
    q = ref(''),
    status = ref(''),
    error = ref(''),
    busy = ref(false);
const filtered = computed(() =>
    items.value.filter(
        (p) => (!status.value || p.status === status.value) && p.productName.includes(q.value),
    ),
);
async function load() {
    busy.value = true;
    try {
        items.value = await api.adminProducts();
        error.value = '';
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
    }
}
async function stop(p) {
    if (!confirm(p.productName + ' 판매를 중단할까요?')) return;
    try {
        await api.stopProduct(p.productId);
        await load();
        await s.refreshProducts();
    } catch (e) {
        error.value = e.message;
    }
}
onMounted(load);
</script>
<template>
    <PageHead
        eyebrow="ADMINISTRATION"
        title="Product management"
        subtitle="상품 등록, 수정, 판매 상태 및 재고 관리"
        ><RouterLink v-if="isMock" class="btn" to="/admin/orders">주문 관리 (Mock)</RouterLink
        ><RouterLink class="btn btn-primary" to="/admin/products/new"
            >＋ 상품 등록</RouterLink
        ></PageHead
    >
    <div class="metric-grid">
        <div class="metric">
            <p>전체 상품</p>
            <strong class="stat-number">{{ items.length }}</strong>
        </div>
        <div class="metric">
            <p>판매 중</p>
            <strong class="stat-number">{{
                items.filter((p) => p.status === 'ON_SALE').length
            }}</strong>
        </div>
        <div class="metric">
            <p>판매 중단</p>
            <strong class="stat-number">{{
                items.filter((p) => p.status === 'OFF_SALE').length
            }}</strong>
        </div>
        <div class="metric">
            <p>품절</p>
            <strong class="stat-number">{{ items.filter((p) => !p.stockQuantity).length }}</strong>
        </div>
    </div>
    <div class="c-admin-toolbar">
        <div class="tabs">
            <button
                v-for="[v, l] in [
                    ['', '전체'],
                    ['ON_SALE', '판매 중'],
                    ['OFF_SALE', '판매 중단'],
                ]"
                :key="v"
                class="tab"
                :class="{ active: status === v }"
                @click="status = v"
            >
                {{ l }}
            </button>
        </div>
        <input class="input" v-model="q" placeholder="상품명 검색" />
    </div>
    <p class="error-text">{{ error }}</p>
    <p v-if="busy">불러오는 중</p>
    <div class="table-wrap">
        <table class="data-table">
            <thead>
                <tr>
                    <th>상품</th>
                    <th>카테고리</th>
                    <th>가격</th>
                    <th>재고</th>
                    <th>상태</th>
                    <th>관리</th>
                </tr>
            </thead>
            <tbody>
                <tr v-for="p in filtered" :key="p.productId">
                    <td>
                        <div class="c-admin-product">
                            <img :src="p.imageUrl" :alt="p.productName" /><strong>{{
                                p.productName
                            }}</strong>
                        </div>
                    </td>
                    <td>
                        {{ s.categories.find((c) => c.categoryId === p.categoryId)?.categoryName }}
                    </td>
                    <td>{{ p.price.toLocaleString() }}원</td>
                    <td>{{ p.stockQuantity }}</td>
                    <td>{{ p.status }}</td>
                    <td>
                        <div class="button-row">
                            <RouterLink class="btn btn-small" :to="'/admin/products/' + p.productId"
                                >수정</RouterLink
                            ><button
                                class="btn btn-small"
                                :disabled="p.status === 'OFF_SALE'"
                                @click="stop(p)"
                            >
                                판매 중단
                            </button>
                        </div>
                    </td>
                </tr>
                <tr v-if="!filtered.length">
                    <td colspan="6">상품이 없습니다.</td>
                </tr>
            </tbody>
        </table>
    </div>
</template>
