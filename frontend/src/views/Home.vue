<script setup>
import { useShop } from '../store.js';
import ProductCard from '../components/ProductCard.vue';
import HeartIcon from '../components/HeartIcon.vue';
const s = useShop();
const steps = [
    ['01 / DISCOVER', '나를 알아가는 설문', '답변으로 살펴보는 나의 체형 특성과 취향'],
    ['02 / TRY ON', '찜하고, 미리 입어보기', '내 사진으로 확인하는 다양한 코디와 실루엣'],
    ['03 / STYLE', '선택을 돕는 스타일링', '디자인을 중심으로 살펴보는 어울림의 이유와 코디 팁'],
];
</script>
<template>
    <div class="home-page">
        <section class="home-hero" aria-labelledby="hero-title">
            <div class="hero-copy">
                <p class="eyebrow">THE FIT / PERSONAL WARDROBE</p>
                <h1 id="hero-title">Find your<br /><em>fit.</em></h1>
                <p>마음에 드는 옷을,<br />내 사진에 먼저 입어보세요.</p>
                <div class="hero-actions">
                    <RouterLink class="btn btn-primary" to="/fitting">AI 피팅 시작</RouterLink
                    ><RouterLink class="btn" to="/products">상품 둘러보기</RouterLink>
                </div>
            </div>
            <div class="hero-photo">
                <img src="/images/hero.jpg" alt="아이보리 니트와 브라운 팬츠를 입은 모델" />
                <figcaption>YOUR STYLE, YOUR OWN WAY.</figcaption>
            </div>
            <aside class="hero-steps">
                <p class="eyebrow">FIND YOUR FIT</p>
                <div v-for="step in steps" :key="step[0]" class="hero-step">
                    <span class="step-kicker">{{ step[0] }}</span>
                    <h3>{{ step[1] }}</h3>
                    <p>{{ step[2] }}</p>
                </div>
            </aside>
        </section>
        <div class="home-category-bar">
            <span class="category-label">EXPLORE THE EDIT</span
            ><RouterLink class="tab active" to="/products">전체</RouterLink
            ><RouterLink
                v-for="c in s.categories"
                :key="c.categoryId"
                class="tab"
                :to="{ path: '/products', query: { categoryId: c.categoryId } }"
                >{{ c.categoryName }}</RouterLink
            >
        </div>
        <section class="section">
            <div class="section-head">
                <div>
                    <p class="eyebrow">CURATED BY THE FIT</p>
                    <h2>The daily edit.</h2>
                </div>
                <RouterLink class="link-arrow" to="/products">전체보기 →</RouterLink>
            </div>
            <div v-if="s.products.length" class="product-grid">
                <ProductCard v-for="p in s.products.slice(0, 5)" :key="p.productId" :product="p" />
            </div>
            <div v-else class="empty-state">새로운 상품을 준비하고 있어요.</div>
        </section>
        <section class="home-story">
            <div>
                <p class="eyebrow">A LITTLE CLOSER TO YOUR STYLE</p>
                <h2>Your wardrobe,<br />reimagined.</h2>
                <p>
                    마음에 드는 옷은 하트로 모아 두세요.<br />피팅룸에서 조합하고, 비교하고, 나만의
                    코디로 저장해 보세요.
                </p>
                <RouterLink class="link-arrow" to="/wishlist">찜한 상품 보러가기 →</RouterLink>
            </div>
            <div class="story-steps">
                <div>
                    <strong><HeartIcon :size="18" /> 마음에 담기</strong>
                    <p>눈에 들어오는 상품을 하트로 모으기</p>
                </div>
                <div>
                    <strong>✧ 나에게 입히기</strong>
                    <p>한 벌부터 조합까지 가상으로 확인하기</p>
                </div>
                <div>
                    <strong>□ 코디로 남기기</strong>
                    <p>마음에 드는 결과를 나만의 옷장에 저장</p>
                </div>
            </div>
        </section>
    </div>
</template>
