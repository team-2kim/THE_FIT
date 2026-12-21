<script setup>
import { ref, computed } from 'vue';
import { useShop } from '../store.js';
import { useRouter, useRoute } from 'vue-router';
import HeartIcon from './HeartIcon.vue';
import { isProductSoldOut } from '../api/domain.js';

const props = defineProps({ product: Object });
const s = useShop(),
    r = useRouter(),
    route = useRoute(),
    busy = ref(false),
    error = ref('');
const liked = computed(() => s.wishlist.some((p) => p.productId === props.product.productId));
const soldOut = computed(() => isProductSoldOut(props.product));
async function toggle() {
    if (!s.member) return r.push({ path: '/login', query: { next: route.fullPath } });
    busy.value = true;
    try {
        await s.heart(props.product.productId);
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
    }
}
</script>
<template>
    <article class="product-card">
        <div class="product-image">
            <RouterLink :to="'/products/' + product.productId"
                ><img
                    :src="product.imageUrl"
                    :alt="product.productName"
                    loading="lazy" /></RouterLink
            ><button
                class="icon-btn heart-btn"
                :aria-label="liked ? '찜 해제' : '찜 등록'"
                :aria-pressed="liked"
                :disabled="busy"
                @click="toggle"
            >
                <HeartIcon :active="liked" /></button
            ><span v-if="product.status === 'OFF_SALE' || soldOut" class="image-badge">{{
                product.status === 'OFF_SALE' ? '판매 중단' : '품절'
            }}</span>
        </div>
        <div class="product-meta">
            <span class="product-style">{{
                s.styles.find((x) => x.styleId === product.styleId)?.styleName
            }}</span><RouterLink class="product-name" :to="'/products/' + product.productId">{{
                product.productName
            }}</RouterLink
            ><span class="product-price">{{ product.price.toLocaleString() }}원</span>
            <p v-if="error" class="error-text">{{ error }}</p>
        </div>
        <slot />
    </article>
</template>
