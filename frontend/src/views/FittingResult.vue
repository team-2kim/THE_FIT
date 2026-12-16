<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { usePreview } from '../previewStore.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';

const route = useRoute();
const router = useRouter();
const p = usePreview();
const shop = useShop();
const message = ref('');
const loading = ref(!isMock);
const response = ref(null);
const originalUrl = ref('');
const imageKey = ref(0);
const imageRetry = ref(0);
let controller;
let originalObjectUrl = '';
const result = computed(() => p.data.results.find((x) => String(x.id) === route.params.id));
const report = computed(() => route.path.endsWith('/report'));
async function load() {
    controller?.abort();
    controller = new AbortController();
    loading.value = true;
    message.value = '';
    try {
        const data = await api.getVirtualFitting(route.params.id, { signal: controller.signal });
        if (shop.member?.memberId == null) return;
        response.value = data;
        if (originalObjectUrl) URL.revokeObjectURL(originalObjectUrl);
        originalObjectUrl = '';
        originalUrl.value = '';
        if (data.originalImageId && data.originalImageUrl) {
            try {
                const blob = await api.getVirtualFittingOriginalImage(data.originalImageId, {
                    signal: controller.signal,
                });
                originalObjectUrl = URL.createObjectURL(blob);
                originalUrl.value = originalObjectUrl;
            } catch {
                originalUrl.value = '';
            }
        }
        imageKey.value++;
    } catch (e) {
        if (e.name === 'AbortError') return;
        if (e.status === 401) {
            shop.clear();
            await router.replace({ path: '/login', query: { next: route.fullPath } });
        } else message.value = e.message || '피팅 결과를 불러오지 못했습니다.';
    } finally {
        loading.value = false;
    }
}
async function refreshImage() {
    if (imageRetry.value >= 2) {
        message.value = '결과 이미지를 불러오지 못했습니다. 결과를 다시 조회해 주세요.';
        return;
    }
    imageRetry.value++;
    try {
        const latest = await api.getVirtualFitting(route.params.id);
        if (latest.status === 'COMPLETED' && latest.resultImageUrl) {
            response.value = latest;
            imageKey.value++;
        } else message.value = '결과 이미지 주소를 갱신할 수 없습니다.';
    } catch (e) {
        message.value = e.message;
    }
}
function cart() {
    message.value = '장바구니 기능은 이번 가상 피팅 연동 범위에 포함되지 않습니다.';
}
onMounted(() => {
    if (!isMock) load();
});
onUnmounted(() => {
    controller?.abort();
    if (originalObjectUrl) URL.revokeObjectURL(originalObjectUrl);
});
</script>
<template>
    <template v-if="isMock">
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
    <template v-else>
        <PageHead
            eyebrow="YOUR VIRTUAL FIT"
            :title="report ? 'Style report.' : 'Your fitting result.'"
            subtitle="백엔드에 저장된 가상 피팅 결과입니다."
        />
        <div v-if="loading" class="loading"><span class="spinner" /></div>
        <div v-else-if="message && !response" class="empty-state">
            <p>{{ message }}</p>
            <button class="btn" @click="load">다시 조회</button
            ><RouterLink class="btn" to="/fitting">피팅룸</RouterLink>
        </div>
        <div v-else-if="response?.status !== 'COMPLETED'" class="empty-state">
            <h2>
                {{
                    response?.status === 'FAILED'
                        ? '피팅 처리에 실패했습니다.'
                        : '피팅이 아직 완료되지 않았습니다.'
                }}
            </h2>
            <p>{{ response?.errorCode || response?.status }}</p>
            <RouterLink class="btn" to="/fitting-processing">처리 상태 확인</RouterLink>
        </div>
        <div v-else class="aa-result-layout">
            <section>
                <div class="aa-result-images">
                    <figure>
                        <img
                            v-if="originalUrl"
                            :src="originalUrl"
                            alt="피팅에 사용한 원본 전신사진"
                        />
                        <div v-else class="empty-state">
                            원본 전신사진을 현재 불러올 수 없습니다.
                        </div>
                        <figcaption class="aa-figure-label">ORIGINAL PHOTO</figcaption>
                    </figure>
                    <figure>
                        <img
                            :key="imageKey"
                            :src="response.resultImageUrl"
                            alt="가상 피팅 결과"
                            @error="refreshImage"
                        />
                        <figcaption class="aa-figure-label">
                            AI VIRTUAL FIT · {{ response.modelVersion || 'MODEL' }}
                        </figcaption>
                    </figure>
                </div>
                <p v-if="message" class="error-text" role="alert">{{ message }}</p>
            </section>
            <aside class="aa-result-side">
                <p class="eyebrow">YOUR FITTING</p>
                <h2>{{ report ? '스타일링 리포트' : '선택한 코디' }}</h2>
                <div v-for="item in response.products" :key="item.productId" class="aa-item-row">
                    <img :src="item.imageUrl" :alt="item.productName" />
                    <div>
                        <strong>{{ item.productName }}</strong><span
                            >{{ Number(item.price).toLocaleString() }}원</span
                        >
                    </div>
                </div>
                <p v-if="report" class="notice">
                    스타일링 리포트 API 연동은 다음 단계에서 제공됩니다.
                </p>
                <div class="stack">
                    <RouterLink class="btn btn-primary" to="/fitting/closet">착장 보관함</RouterLink
                    ><RouterLink class="btn" to="/fitting">새 피팅 요청</RouterLink>
                </div>
            </aside>
        </div>
    </template>
</template>
