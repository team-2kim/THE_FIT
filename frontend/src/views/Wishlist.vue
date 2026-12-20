<script setup>
import { computed, ref } from 'vue';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
import ProductCard from '../components/ProductCard.vue';
import AccountLayout from '../components/AccountLayout.vue';

const s = useShop(),
    q = ref('');
const items = computed(() => s.wishlist.filter((p) => p.productName.includes(q.value)));
</script>
<template>
    <PageHead
        eyebrow="MY SELECTION"
        title="Wishlist"
        subtitle="마음에 드는 상품을 모아 나만의 스타일을 만들어 보세요."
        ><RouterLink class="btn btn-primary" to="/fitting"> 피팅룸 이동 </RouterLink></PageHead
    >
    <AccountLayout>
        <div class="catalog-inline-search wishlist-search">
            <input v-model="q" placeholder="찜 상품 검색" />
        </div>
        <div v-if="!items.length" class="empty-state">
            <h2>찜 상품이 없어요.</h2>
            <RouterLink class="btn" to="/products">상품 둘러보기</RouterLink>
        </div>
        <div v-else class="product-grid">
            <ProductCard v-for="p in items" :key="p.productId" :product="p" />
        </div>
    </AccountLayout>
</template>
