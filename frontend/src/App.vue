<script setup>
import { computed, ref, onMounted, watch } from 'vue';
import { useRouter, useRoute } from 'vue-router';
import { useShop } from './store.js';
import { isMock } from './api/index.js';
import HeartIcon from './components/HeartIcon.vue';
import BackToTop from './components/BackToTop.vue';
const s = useShop(),
    router = useRouter(),
    route = useRoute();
const ready = ref(false),
    failure = ref(''),
    q = ref('');
const isPaymentFlow = computed(() => Boolean(route.meta.paymentFlow));
function guard() {
    if (!ready.value || isPaymentFlow.value) return;
    if (route.meta.preview && !isMock) {
        router.replace('/403');
        return;
    }
    if ((route.meta.auth || route.meta.admin) && !s.member)
        router.replace({ path: '/login', query: { next: route.fullPath } });
    else if (route.meta.admin && s.member?.role !== 'ADMIN') router.replace('/403');
}
watch(() => route.fullPath, guard);
watch(() => s.member, guard);
async function init() {
    if (isPaymentFlow.value) {
        ready.value = true;
        return;
    }
    failure.value = '';
    try {
        await s.init();
        ready.value = true;
        guard();
    } catch (e) {
        failure.value = e.message;
    }
}
onMounted(init);
watch(isPaymentFlow, (isPayment, wasPayment) => {
    if (wasPayment && !isPayment) {
        ready.value = false;
        void init();
    }
});
function search() {
    router.push({ path: '/products', query: { q: q.value } });
}
async function logout() {
    await s.logout();
    router.push('/');
}
</script>
<template>
    <div v-if="isMock && !isPaymentFlow" class="demo-banner">
        THE FIT · MVP 1 개발 모드 — 실제 인증 및 AI 분석 미연동
    </div>
    <header v-if="!isPaymentFlow" id="app-header">
        <div class="container header-main">
            <RouterLink class="logo" to="/">THE FIT.</RouterLink>
            <form class="header-search" @submit.prevent="search">
                <input
                    v-model="q"
                    placeholder="상품을 검색해 보세요"
                    aria-label="상품 검색"
                /><button class="icon-btn" aria-label="검색">⌕</button>
            </form>
            <div class="header-account">
                <RouterLink class="header-cart-link" to="/cart"
                    >장바구니<span
                        v-if="!isMock && s.member && s.cart.totalQuantity > 0"
                        class="cart-count"
                        aria-label="장바구니 상품 수량"
                        >{{ s.cart.totalQuantity }}</span
                    ></RouterLink
                ><RouterLink to="/wishlist">
                    <HeartIcon :size="17" /> 찜
                    <span v-if="s.member">{{ s.wishlist.length }}</span> </RouterLink
                ><template v-if="s.member"
                    ><RouterLink to="/mypage">{{ s.member.nickname }} 님</RouterLink
                    ><button class="text-button" @click="logout">로그아웃</button></template
                ><template v-else
                    ><RouterLink to="/login">로그인</RouterLink
                    ><RouterLink to="/signup">회원가입</RouterLink></template
                >
            </div>
        </div>
        <div v-if="s.member" class="container header-mobile-fitting">
            <RouterLink class="nav-fitting" to="/fitting">
                <svg class="nav-fitting-icon" viewBox="0 0 24 24" aria-hidden="true" fill="none">
                    <path
                        d="M12 9.5V8.1a1.8 1.8 0 1 0-1.8-1.8M12 9.5l8 4.5a1.8 1.8 0 0 1-.9 3.4H4.9a1.8 1.8 0 0 1-.9-3.4l8-4.5Z"
                        stroke="currentColor"
                        stroke-width="1.5"
                        stroke-linecap="round"
                        stroke-linejoin="round"
                    />
                </svg>
                <span>FITTING ROOM</span>
            </RouterLink>
        </div>
        <div class="nav-border">
            <nav class="container main-nav">
                <RouterLink class="nav-link" to="/products">전체 상품</RouterLink
                ><RouterLink
                    v-for="c in s.categories.filter((c) => !c.parentCategoryId)"
                    :key="c.categoryId"
                    class="nav-link"
                    :to="{ path: '/products', query: { categoryId: c.categoryId } }"
                    >{{ c.categoryName }}</RouterLink
                ><RouterLink v-if="s.member" class="nav-fitting" to="/fitting"
                    ><svg
                        class="nav-fitting-icon"
                        viewBox="0 0 24 24"
                        aria-hidden="true"
                        fill="none"
                    >
                        <path
                            d="M12 9.5V8.1a1.8 1.8 0 1 0-1.8-1.8M12 9.5l8 4.5a1.8 1.8 0 0 1-.9 3.4H4.9a1.8 1.8 0 0 1-.9-3.4l8-4.5Z"
                            stroke="currentColor"
                            stroke-width="1.5"
                            stroke-linecap="round"
                            stroke-linejoin="round"
                        />
                    </svg>
                    <span>FITTING ROOM</span></RouterLink
                ><RouterLink
                    v-if="isMock && s.member?.role === 'ADMIN'"
                    class="nav-admin"
                    to="/admin"
                    >관리자</RouterLink
                >
            </nav>
        </div>
    </header>
    <main id="app" :class="{ 'payment-flow-app': isPaymentFlow }">
        <RouterView v-if="isPaymentFlow" />
        <template v-else>
            <div v-if="failure" class="empty-state">
                <p>{{ failure }}</p>
                <button class="btn" @click="init">재시도</button>
            </div>
            <div v-else-if="!ready" class="loading">
                <span class="spinner"></span>
                <p>불러오는 중</p>
            </div>
            <RouterView
                v-else-if="
                    (!route.meta.preview || isMock) &&
                    ((!route.meta.auth && !route.meta.admin) ||
                        (s.member && (!route.meta.admin || s.member.role === 'ADMIN')))
                "
                v-slot="{ Component }"
            >
                <KeepAlive include="Catalog" :max="1">
                    <component :is="Component" :key="route.path" />
                </KeepAlive>
            </RouterView>
        </template>
    </main>
    <footer v-if="!isPaymentFlow" id="app-footer">
        <div class="container footer-inner">
            <div>
                <RouterLink class="logo" to="/">THE FIT.</RouterLink>
                <p>Find your fit. Find your style.</p>
            </div>
            <div class="footer-links">
                <RouterLink to="/products">SHOP</RouterLink
                ><RouterLink v-if="s.member" to="/fitting">FITTING ROOM</RouterLink
                ><RouterLink to="/mypage">MY PAGE</RouterLink>
            </div>
            <p class="footer-note">SSAFY PROJECT · MVP 1</p>
        </div>
    </footer>
    <BackToTop v-if="!isPaymentFlow" />
</template>
