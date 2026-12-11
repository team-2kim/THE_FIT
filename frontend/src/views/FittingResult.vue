<script setup>
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { usePreview } from '../previewStore.js';
import PageHead from '../components/PageHead.vue';
const route = useRoute(),
    router = useRouter(),
    p = usePreview(),
    message = ref(''),
    result = computed(() => p.data.results.find((x) => String(x.id) === route.params.id)),
    report = computed(() => route.path.endsWith('/report'));
function cart() {
    try {
        for (const item of result.value.items) p.add(item);
        router.push('/cart');
    } catch (e) {
        message.value = e.message;
    }
}
</script>
<template>
    <PageHead
        eyebrow="YOUR VIRTUAL FIT"
        :title="report ? 'Style report.' : 'Your fitting result.'"
        subtitle="실제 AI 결과가 아닌 화면 검증용 샘플입니다."
    />
    <div v-if="result" class="aa-result-layout">
        <section>
            <div class="aa-result-images">
                <figure>
                    <img :src="result.originalUrl" alt="원본 사진" />
                    <figcaption class="aa-figure-label">ORIGINAL PHOTO</figcaption>
                </figure>
                <figure>
                    <img :src="result.imageUrl" alt="피팅 예시 이미지" />
                    <figcaption class="aa-figure-label">MOCK SAMPLE · 합성 아님</figcaption>
                </figure>
            </div>
            <p class="notice">
                샘플 모델 사진은 선택한 옷 또는 회원의 실제 합성 결과를 나타내지 않습니다.
            </p>
        </section>
        <aside class="aa-result-side">
            <p class="eyebrow">STYLE NOTES</p>
            <h2>선택한 코디</h2>
            <div v-for="item in result.items" :key="item.productId" class="aa-item-row">
                <img :src="item.imageUrl" :alt="item.productName" />
                <div>
                    <strong>{{ item.productName }}</strong><span
                        >{{ item.price.toLocaleString() }}원</span
                    >
                </div>
            </div>
            <div class="aa-report-summary">
                <p>{{ result.report }}</p>
                <div v-if="report" class="aa-report-sections">
                    <article v-for="item in result.items" :key="item.productId">
                        <h3>{{ item.productName }}</h3>
                        <p>
                            핏: {{ item.fit || '정보 없음' }} · 기장:
                            {{ item.length || '정보 없음' }} · 소재:
                            {{ item.material || '정보 없음' }}
                        </p>
                    </article>
                </div>
            </div>
            <div class="stack">
                <button class="btn btn-primary" @click="result.saved = !result.saved">
                    {{ result.saved ? '보관 해제' : '코디 저장' }}</button><RouterLink
                    class="btn"
                    :to="'/fitting/results/' + result.id + '/report'"
                    >AI 착장 이유 보기 (샘플)</RouterLink
                ><RouterLink class="btn" to="/fitting/closet">착장 비교 및 보관함</RouterLink
                ><button class="btn" @click="cart">장바구니 담기 (Mock)</button
                ><RouterLink class="btn" to="/fitting">다시 피팅하기</RouterLink>
                <p class="error-text">{{ message }}</p>
            </div>
        </aside>
    </div>
    <div v-else class="empty-state">
        <p>현재 세션에 피팅 결과가 없습니다.</p>
        <RouterLink class="btn" to="/fitting">피팅룸</RouterLink>
    </div>
</template>
