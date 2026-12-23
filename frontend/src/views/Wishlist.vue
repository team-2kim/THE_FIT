<script setup>
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
import ProductCard from '../components/ProductCard.vue';
import AccountLayout from '../components/AccountLayout.vue';
import ActionModal from '../components/ActionModal.vue';
import ToastNotice from '../components/ToastNotice.vue';

const shop = useShop();
const router = useRouter();
const query = ref('');
const confirmOpen = ref(false);
const busy = ref(false);
const modalError = ref('');
const toastMessage = ref('');
const toastKey = ref(0);
const items = computed(() =>
    shop.wishlist.filter((product) => product.productName?.includes(query.value.trim())),
);

async function clearAll() {
    if (busy.value || !shop.wishlist.length) return;
    busy.value = true;
    modalError.value = '';
    try {
        await shop.clearWishlist();
        confirmOpen.value = false;
        toastMessage.value = '찜한 상품을 모두 해제했어요.';
        toastKey.value += 1;
    } catch (error) {
        if (error.status === 401) {
            confirmOpen.value = false;
            await router.replace({ path: '/login', query: { next: '/wishlist' } });
        } else {
            modalError.value =
                error.message || '찜 상품을 해제하지 못했습니다. 다시 시도해 주세요.';
        }
    } finally {
        busy.value = false;
    }
}

function closeConfirm() {
    if (busy.value) return;
    confirmOpen.value = false;
    modalError.value = '';
}
</script>

<template>
    <PageHead
        eyebrow="MY SELECTION"
        title="찜 상품"
        subtitle="마음에 드는 상품을 모아 나만의 스타일을 만들어 보세요."
    >
        <RouterLink class="btn btn-primary" to="/fitting">피팅룸 이동</RouterLink>
    </PageHead>
    <AccountLayout>
        <div class="wishlist-toolbar">
            <p>
                찜한 상품 <strong>{{ shop.wishlist.length }}</strong>
            </p>
            <button
                v-if="shop.wishlist.length"
                class="wishlist-clear-button"
                type="button"
                :disabled="busy"
                @click="
                    modalError = '';
                    confirmOpen = true;
                "
            >
                전체 해제
            </button>
        </div>
        <div class="catalog-inline-search wishlist-search">
            <input v-model="query" placeholder="찜 상품 검색" aria-label="찜 상품 검색" />
        </div>
        <div v-if="!shop.wishlist.length" class="empty-state">
            <h2>찜 상품이 없어요.</h2>
            <RouterLink class="btn" to="/products">상품 둘러보기</RouterLink>
        </div>
        <div v-else-if="!items.length" class="empty-state">
            <h2>검색 결과가 없습니다.</h2>
            <p>다른 검색어로 찾아보세요.</p>
        </div>
        <div v-else class="product-grid">
            <ProductCard v-for="product in items" :key="product.productId" :product="product" />
        </div>
    </AccountLayout>
    <ActionModal
        :open="confirmOpen"
        eyebrow="WISHLIST"
        title="찜한 상품을 모두 해제할까요?"
        :description="
            query.trim()
                ? `현재 검색 결과만이 아니라 찜한 상품 전체 ${shop.wishlist.length}개가 모두 해제됩니다.`
                : `찜한 상품 ${shop.wishlist.length}개가 모두 해제됩니다.`
        "
        confirm-label="전체 해제"
        initial-focus="cancel"
        :busy="busy"
        :error="modalError"
        @close="closeConfirm"
        @confirm="clearAll"
    />
    <ToastNotice v-if="toastMessage" :key="toastKey" :message="toastMessage" />
</template>
