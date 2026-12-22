<script setup>
import { isMock } from '../api/index.js';
import { useShop } from '../store.js';

const s = useShop();
const links = [
    { to: '/mypage', label: '마이페이지' },
    { to: '/mypage/edit', label: '회원정보 수정' },
    { to: '/mypage/addresses', label: '배송지 관리' },
    { to: '/profile', label: '체형 프로필' },
    { to: '/photo', label: '전신사진' },
    ...(isMock
        ? [
              { to: '/orders', label: '주문 내역' },
              { to: '/fitting/closet', label: '착장 보관함' },
          ]
        : []),
    { to: '/wishlist', label: '찜 상품' },
    { to: '/mypage/withdraw', label: '회원탈퇴' },
];
</script>

<template>
    <div v-if="s.member" class="account-layout">
        <aside class="account-sidebar">
            <div class="sidebar-user">
                <span class="avatar">{{ s.member.nickname.slice(0, 1) }}</span>
                <strong>{{ s.member.nickname }}</strong>
            </div>
            <nav aria-label="마이페이지 메뉴">
                <RouterLink
                    v-for="link in links"
                    :key="link.to"
                    class="side-link"
                    exact-active-class="active"
                    :to="link.to"
                >
                    {{ link.label }}
                </RouterLink>
            </nav>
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
