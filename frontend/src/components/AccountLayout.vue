<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';

import { isMock } from '../api/index.js';
import { centeredMenuScrollLeft } from '../api/account-menu-domain.js';
import { useShop } from '../store.js';

const s = useShop();
const route = useRoute();
const menuNav = ref(null);
const canScrollBefore = ref(false);
const canScrollAfter = ref(false);
const links = [
    { to: '/mypage', label: '마이페이지' },
    { to: '/mypage/edit', label: '회원정보 수정' },
    { to: '/mypage/addresses', label: '배송지 관리' },
    { to: '/profile', label: '체형 프로필' },
    { to: '/photo', label: '전신사진' },
    { to: isMock ? '/orders' : '/mypage/orders', label: '주문 내역' },
    { to: '/mypage/closet', label: '착장 보관함' },
    { to: '/wishlist', label: '찜 상품' },
    { to: '/mypage/withdraw', label: '회원탈퇴' },
];

let frame = 0;

function isActiveLink(link) {
    return (
        route.path === link.to || (link.to !== '/mypage' && route.path.startsWith(`${link.to}/`))
    );
}

function updateMenuOverflow() {
    const nav = menuNav.value;
    if (!nav || !window.matchMedia('(max-width: 680px)').matches) {
        canScrollBefore.value = false;
        canScrollAfter.value = false;
        return;
    }
    canScrollBefore.value = nav.scrollLeft > 1;
    canScrollAfter.value = nav.scrollLeft + nav.clientWidth < nav.scrollWidth - 1;
}

async function revealActiveMenu() {
    await nextTick();
    if (frame) cancelAnimationFrame(frame);
    frame = requestAnimationFrame(() => {
        frame = 0;
        const nav = menuNav.value;
        if (!nav || !window.matchMedia('(max-width: 680px)').matches) {
            updateMenuOverflow();
            return;
        }
        const activeLink = nav.querySelector('.side-link.active');
        if (!activeLink) {
            updateMenuOverflow();
            return;
        }

        const navRect = nav.getBoundingClientRect();
        const linkRect = activeLink.getBoundingClientRect();
        const target = centeredMenuScrollLeft({
            currentScrollLeft: nav.scrollLeft,
            containerLeft: navRect.left,
            itemLeft: linkRect.left,
            containerWidth: nav.clientWidth,
            itemWidth: linkRect.width,
            maxScrollLeft: nav.scrollWidth - nav.clientWidth,
        });
        const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        nav.scrollTo({ left: target, behavior: reducedMotion ? 'auto' : 'smooth' });
        requestAnimationFrame(updateMenuOverflow);
    });
}

watch(
    () => route.fullPath,
    () => void revealActiveMenu(),
    { flush: 'post' },
);

onMounted(() => {
    menuNav.value?.addEventListener('scroll', updateMenuOverflow, { passive: true });
    window.addEventListener('resize', revealActiveMenu, { passive: true });
    void revealActiveMenu();
});

onBeforeUnmount(() => {
    menuNav.value?.removeEventListener('scroll', updateMenuOverflow);
    window.removeEventListener('resize', revealActiveMenu);
    if (frame) cancelAnimationFrame(frame);
});
</script>

<template>
    <div v-if="s.member" class="account-layout">
        <aside class="account-sidebar">
            <div class="sidebar-user">
                <span class="avatar">{{ s.member.nickname.slice(0, 1) }}</span>
                <strong>{{ s.member.nickname }}</strong>
            </div>
            <div
                class="account-sidebar-nav-shell"
                :class="{
                    'can-scroll-before': canScrollBefore,
                    'can-scroll-after': canScrollAfter,
                }"
            >
                <nav ref="menuNav" aria-label="마이페이지 메뉴">
                    <RouterLink
                        v-for="link in links"
                        :key="link.to"
                        class="side-link"
                        :class="{ active: isActiveLink(link) }"
                        :aria-current="isActiveLink(link) ? 'page' : undefined"
                        :to="link.to"
                    >
                        {{ link.label }}
                    </RouterLink>
                </nav>
            </div>
        </aside>
        <section class="account-main">
            <slot />
        </section>
    </div>
</template>

<style scoped>
/* Keep the existing account sidebar layout while allowing its content to fit narrower columns. */
@media (min-width: 681px) and (max-width: 1000px) {
    .account-main :deep(.aa-body-result),
    .account-main :deep(.aa-photo-layout) {
        grid-template-columns: minmax(0, 1fr);
    }
}

@media (min-width: 901px) and (max-width: 1200px) {
    .account-main :deep(.product-grid) {
        grid-template-columns: repeat(4, minmax(0, 1fr));
    }
}
</style>
