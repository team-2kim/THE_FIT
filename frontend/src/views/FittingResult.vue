<script setup>
import { computed, onUnmounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { isSampleModelUrl } from '../api/photo-domain.js';
import { usePreview } from '../previewStore.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
import OutfitCartModal from '../components/OutfitCartModal.vue';
import StylingReportModal from '../components/StylingReportModal.vue';
import { stylingReportButtonLabel } from '../styling-report-domain.js';

const route = useRoute();
const router = useRouter();
const preview = usePreview();
const shop = useShop();
const message = ref('');
const loading = ref(!isMock);
const response = ref(null);
const reportOpen = ref(false);
const reportStatus = ref('');
const reportBusy = ref(false);
const saveRequesting = ref(false);
const saveMessage = ref('');
const outfitCartOpen = ref(false);
const originalUrl = ref('');
const imageKey = ref(0);
const imageRetry = ref(0);
let controller;
let originalObjectUrl = '';

const result = computed(() =>
    preview.data.results.find((item) => String(item.id) === String(route.params.id)),
);
const legacyReportRoute = computed(() => route.path.endsWith('/report'));
const reportTargetId = computed(() => (isMock ? result.value?.id : response.value?.fittingId));
const reportImageUrl = computed(() =>
    isMock ? result.value?.imageUrl || '' : response.value?.resultImageUrl || '',
);
const reportProducts = computed(() =>
    isMock ? result.value?.items || [] : response.value?.products || [],
);

async function redirectIfUnauthorized(error) {
    if (error.status !== 401) return false;
    shop.clear();
    await router.replace({ path: '/login', query: { next: route.fullPath } });
    return true;
}

async function load() {
    if (isMock) return;
    outfitCartOpen.value = false;
    response.value = null;
    controller?.abort();
    controller = new AbortController();
    const activeController = controller;
    const signal = activeController.signal;
    loading.value = true;
    message.value = '';
    saveMessage.value = '';
    try {
        const data = await api.getVirtualFitting(route.params.id, { signal });
        if (signal.aborted || shop.member?.memberId == null) return;
        response.value = data;
        if (originalObjectUrl) URL.revokeObjectURL(originalObjectUrl);
        originalObjectUrl = '';
        originalUrl.value = '';
        if (!data.originalImageId && isSampleModelUrl(data.originalImageUrl)) {
            originalUrl.value = data.originalImageUrl;
        } else if (data.originalImageId && data.originalImageUrl) {
            try {
                const blob = await api.getVirtualFittingOriginalImage(data.originalImageId, {
                    signal,
                });
                if (signal.aborted) return;
                originalObjectUrl = URL.createObjectURL(blob);
                originalUrl.value = originalObjectUrl;
            } catch {
                originalUrl.value = '';
            }
        }
        imageKey.value++;
    } catch (error) {
        if (error.name === 'AbortError') return;
        if (error.status === 401) {
            shop.clear();
            await router.replace({ path: '/login', query: { next: route.fullPath } });
        } else message.value = error.message || '피팅 결과를 불러오지 못했습니다.';
    } finally {
        if (controller === activeController && !signal.aborted) loading.value = false;
    }
}

async function refreshImage() {
    if (imageRetry.value >= 2) {
        message.value = '결과 이미지를 불러오지 못했습니다. 결과를 다시 조회해 주세요.';
        return;
    }
    imageRetry.value++;
    try {
        const latest = await api.getVirtualFitting(route.params.id, { signal: controller?.signal });
        if (latest.status === 'COMPLETED' && latest.resultImageUrl) {
            response.value = latest;
            imageKey.value++;
        } else message.value = '결과 이미지 주소를 갱신할 수 없습니다.';
    } catch (error) {
        if (error.name !== 'AbortError') message.value = error.message;
    }
}

function openReport() {
    outfitCartOpen.value = false;
    reportOpen.value = true;
}

function closeReport() {
    reportOpen.value = false;
    if (legacyReportRoute.value) {
        void router.replace(`/fitting/results/${route.params.id}`);
    }
}

function openOutfitCart() {
    reportOpen.value = false;
    outfitCartOpen.value = true;
}

function refreshReportImage() {
    if (!isMock) void refreshImage();
}

function cart() {
    message.value = '장바구니 기능은 이번 가상 피팅 연동 범위에 포함되지 않습니다.';
}

function viewCart() {
    outfitCartOpen.value = false;
    if (shop.member) void shop.loadCart().catch(() => {});
    void router.push('/cart');
}

async function toggleSaved() {
    if (saveRequesting.value || !response.value) return;
    const memberId = shop.member?.memberId;
    saveRequesting.value = true;
    saveMessage.value = '';
    try {
        const saved = response.value.isSaved;
        const updated = saved
            ? await api.unsaveVirtualFitting(response.value.fittingId)
            : await api.saveVirtualFitting(response.value.fittingId);
        if (shop.member?.memberId !== memberId) return;
        response.value = { ...response.value, isSaved: updated.isSaved, savedAt: updated.savedAt };
    } catch (error) {
        if (error.status === 401) {
            await redirectIfUnauthorized(error);
        } else {
            saveMessage.value = error.message || '보관 상태를 변경하지 못했습니다.';
        }
    } finally {
        saveRequesting.value = false;
    }
}

watch(() => route.params.id, load, { immediate: true });
watch(
    () => [legacyReportRoute.value, result.value?.id, response.value?.status],
    ([legacy, mockResultId, status]) => {
        if (!legacy) {
            reportOpen.value = false;
            return;
        }
        if ((isMock && mockResultId != null) || (!isMock && status === 'COMPLETED')) {
            reportOpen.value = true;
        }
    },
    { immediate: true },
);
watch(
    () => shop.member?.memberId,
    (memberId, previousId) => {
        if (previousId === undefined || memberId === previousId) return;
        controller?.abort();
        response.value = null;
        reportOpen.value = false;
        reportStatus.value = '';
        reportBusy.value = false;
        outfitCartOpen.value = false;
        saveMessage.value = '';
        if (memberId != null) load();
    },
);
onUnmounted(() => {
    controller?.abort();
    if (originalObjectUrl) URL.revokeObjectURL(originalObjectUrl);
});
</script>

<template>
    <template v-if="isMock">
        <PageHead
            eyebrow="YOUR VIRTUAL FIT"
            title="Your fitting result."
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
                        <strong>{{ item.productName }}</strong>
                        <span>{{ item.price.toLocaleString() }}원</span>
                    </div>
                </div>
                <div class="aa-result-actions">
                    <button
                        class="btn btn-primary aa-report-link"
                        type="button"
                        @click="openReport"
                    >
                        <svg viewBox="0 0 24 24" aria-hidden="true" fill="none">
                            <path
                                d="M12 2.8 14.4 9.6 21.2 12 14.4 14.4 12 21.2 9.6 14.4 2.8 12 9.6 9.6 12 2.8Z"
                                stroke="currentColor"
                                stroke-width="1.35"
                                stroke-linejoin="round"
                            />
                        </svg>
                        AI 스타일링 리포트
                    </button>
                    <div class="aa-result-secondary-actions">
                        <button class="btn" @click="result.saved = !result.saved">
                            {{ result.saved ? '보관 해제' : '코디 저장' }}
                        </button>
                        <button class="btn" @click="cart">장바구니 담기 (Mock)</button>
                    </div>
                    <div class="aa-result-tertiary-actions">
                        <RouterLink class="btn" to="/fitting/closet"
                            >착장 비교 및 보관함</RouterLink
                        >
                        <RouterLink class="btn" to="/fitting">다시 피팅하기</RouterLink>
                    </div>
                    <p v-if="message" class="error-text" role="status">{{ message }}</p>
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
            title="Your fitting result."
            subtitle="백엔드에 저장된 가상 피팅 결과입니다."
        />
        <div v-if="loading" class="loading"><span class="spinner" /></div>
        <div v-else-if="message && !response" class="empty-state">
            <p>{{ message }}</p>
            <button class="btn" @click="load">다시 조회</button>
            <RouterLink class="btn" to="/fitting">피팅룸</RouterLink>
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
                        <figcaption class="aa-figure-label">
                            {{
                                !response.originalImageId &&
                                isSampleModelUrl(response.originalImageUrl)
                                    ? 'SAMPLE MODEL'
                                    : 'ORIGINAL PHOTO'
                            }}
                        </figcaption>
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
                <h2>선택한 코디</h2>
                <div v-for="item in response.products" :key="item.productId" class="aa-item-row">
                    <img :src="item.imageUrl" :alt="item.productName" />
                    <div>
                        <strong>{{ item.productName }}</strong>
                        <span>{{ Number(item.price).toLocaleString() }}원</span>
                    </div>
                </div>
                <div class="aa-result-actions">
                    <button
                        class="btn btn-primary aa-report-link"
                        type="button"
                        :aria-busy="reportBusy"
                        @click="openReport"
                    >
                        <svg viewBox="0 0 24 24" aria-hidden="true" fill="none">
                            <path
                                d="M12 2.8 14.4 9.6 21.2 12 14.4 14.4 12 21.2 9.6 14.4 2.8 12 9.6 9.6 12 2.8Z"
                                stroke="currentColor"
                                stroke-width="1.35"
                                stroke-linejoin="round"
                            />
                        </svg>
                        {{ stylingReportButtonLabel(reportStatus, reportBusy) }}
                    </button>
                    <div class="aa-result-secondary-actions">
                        <button class="btn" type="button" @click="openOutfitCart">
                            착장 장바구니 담기
                        </button>
                        <button class="btn" :disabled="saveRequesting" @click="toggleSaved">
                            {{
                                saveRequesting
                                    ? '저장 중…'
                                    : response.isSaved
                                      ? '보관 해제'
                                      : '코디 저장'
                            }}
                        </button>
                    </div>
                    <div class="aa-result-tertiary-actions">
                        <RouterLink class="btn" to="/fitting/closet">착장 보관함</RouterLink>
                        <RouterLink class="btn" to="/fitting">새 피팅 요청</RouterLink>
                    </div>
                </div>
                <p v-if="saveMessage" class="error-text" role="alert">{{ saveMessage }}</p>
            </aside>
        </div>
        <OutfitCartModal
            :open="outfitCartOpen"
            :products="response?.products || []"
            :outfit-key="response?.fittingId || ''"
            @close="outfitCartOpen = false"
            @view-cart="viewCart"
        />
    </template>

    <StylingReportModal
        :open="reportOpen"
        :fitting-id="reportTargetId"
        :member-id="shop.member?.memberId"
        :image-url="reportImageUrl"
        :products="reportProducts"
        :mock="isMock"
        @close="closeReport"
        @state="reportStatus = $event"
        @busy="reportBusy = $event"
        @unauthorized="redirectIfUnauthorized"
        @image-error="refreshReportImage"
    />
</template>
