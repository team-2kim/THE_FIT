<script setup>
import { usePreview } from '../previewStore.js';
const preview = usePreview();
import { ref, onMounted, computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { useShop } from '../store.js';
import HeartIcon from '../components/HeartIcon.vue';
const s = useShop(),
    route = useRoute(),
    r = useRouter(),
    p = ref(null),
    loading = ref(true),
    error = ref(''),
    busy = ref(false);
const liked = computed(() => s.wishlist.some((x) => x.productId === p.value?.productId));
onMounted(async () => {
    try {
        p.value = await api.product(route.params.id);
    } catch (e) {
        error.value = e.message;
    } finally {
        loading.value = false;
    }
});
async function heart(fit = false) {
    if (!s.member) return r.push({ path: '/login', query: { next: route.fullPath } });
    busy.value = true;
    try {
        if (!fit || !liked.value) await s.heart(p.value.productId);
        if (fit) r.push({ path: '/fitting', query: { productId: p.value.productId } });
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
    }
}
function addCart() {
    if (!s.member) {
        r.push({ path: '/login', query: { next: route.fullPath } });
        return;
    }
    try {
        preview.add(p.value);
        r.push('/cart');
    } catch (e) {
        error.value = e.message;
    }
}
</script>
<template>
    <div v-if="loading" class="loading"><span class="spinner" /></div>
    <div v-else-if="!p" class="empty-state">
        <p>{{ error || '상품이 없거나 판매가 중단되었습니다.' }}</p>
        <RouterLink class="btn" to="/products">상품 목록</RouterLink>
    </div>
    <template v-else
        ><div class="breadcrumb">
            <RouterLink to="/">HOME</RouterLink> / <RouterLink to="/products">SHOP</RouterLink> /
            {{ p.productName }}
        </div>
        <div class="detail-grid">
            <div class="detail-photo"><img :src="p.imageUrl" :alt="p.productName" /></div>
            <section class="detail-info">
                <p class="eyebrow">
                    {{ s.styles.find((x) => x.styleId === p.styleId)?.styleName }}
                </p>
                <h1>{{ p.productName }}</h1>
                <p class="detail-price">{{ p.price.toLocaleString() }}원</p>
                <p class="detail-description">{{ p.description }}</p>
                <dl class="attribute-list">
                    <div
                        v-for="[label, k] in [
                            ['핏', 'fit'],
                            ['기장', 'length'],
                            ['넥라인', 'neckline'],
                            ['소재', 'material'],
                            ['재고', 'stockQuantity'],
                        ]"
                        :key="k"
                    >
                        <dt>{{ label }}</dt>
                        <dd>{{ p[k] ?? '정보 없음' }}</dd>
                    </div>
                </dl>
                <p v-if="!p.stockQuantity" class="notice warning">현재 품절된 상품입니다.</p>
                <div class="button-row">
                    <button v-if="isMock" class="btn" :disabled="!p.stockQuantity" @click="addCart">
                        장바구니 담기</button
                    ><button class="btn" :aria-pressed="liked" :disabled="busy" @click="heart()">
                        <HeartIcon :active="liked" />{{ liked ? '찜 해제' : '찜하기' }}</button
                    ><button class="btn btn-primary" :disabled="busy" @click="heart(true)">
                        피팅룸에서 보기
                    </button>
                </div>
                <p class="error-text" v-if="error">{{ error }}</p>
            </section>
        </div></template
    >
</template>
