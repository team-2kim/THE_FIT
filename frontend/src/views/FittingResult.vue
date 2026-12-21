<script setup>
import { computed, onUnmounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { isSampleModelUrl } from '../api/photo-domain.js';
import { usePreview } from '../previewStore.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
import OutfitCartModal from '../components/OutfitCartModal.vue';
import { pollStylingReport, StylingReportPollingTimeoutError } from '../styling-report-poller.js';

const route = useRoute();
const router = useRouter();
const p = usePreview();
const shop = useShop();
const message = ref('');
const loading = ref(!isMock);
const response = ref(null);
const reportResponse = ref(null);
const reportRequesting = ref(false);
const reportMessage = ref('');
const saveRequesting = ref(false);
const saveMessage = ref('');
const outfitCartOpen = ref(false);
const originalUrl = ref('');
const imageKey = ref(0);
const imageRetry = ref(0);
let controller;
let reportPolling = false;
let originalObjectUrl = '';
const result = computed(() => p.data.results.find((x) => String(x.id) === route.params.id));
const report = computed(() => route.path.endsWith('/report'));
const reportStatus = computed(() => reportResponse.value?.status || '');

function reportErrorMessage(error) {
    const messages = {
        BODY_PROFILE_NOT_FOUND: '먼저 체형 정보를 등록한 뒤 다시 요청해 주세요.',
        BODY_PROFILE_NOT_READY: '체형 분석을 완료한 뒤 다시 요청해 주세요.',
        INVALID_BODY_PROFILE: '체형 분석 정보를 확인할 수 없습니다. 프로필을 다시 확인해 주세요.',
        INVALID_PRODUCT_DATA: '선택한 상품 정보를 분석할 수 없습니다.',
        STYLING_REPORT_QUEUE_FULL: '리포트 요청이 많습니다. 잠시 후 다시 요청해 주세요.',
        STYLING_REPORT_UNAVAILABLE:
            '지금은 리포트를 생성할 수 없습니다. 잠시 후 다시 요청해 주세요.',
        VIRTUAL_FITTING_NOT_COMPLETED: '가상 피팅이 완료된 뒤 리포트를 요청할 수 있습니다.',
    };
    return messages[error.code] || error.message || '스타일링 리포트를 불러오지 못했습니다.';
}

async function redirectIfUnauthorized(error) {
    if (error.status !== 401) return false;
    shop.clear();
    await router.replace({ path: '/login', query: { next: route.fullPath } });
    return true;
}

function beginReportPolling(signal) {
    if (reportPolling || signal.aborted) return;
    reportPolling = true;
    void pollStylingReport({
        read: ({ signal: requestSignal }) =>
            api.getStylingReport(route.params.id, { signal: requestSignal }),
        signal,
        onUpdate: (state) => {
            reportResponse.value = state;
            reportMessage.value = '';
        },
    })
        .catch((error) => {
            if (error.name === 'AbortError') return;
            if (error.status === 401) {
                redirectIfUnauthorized(error);
                return;
            }
            if (error instanceof StylingReportPollingTimeoutError) {
                reportMessage.value =
                    '아직 처리 중입니다. 서버 작업을 실패로 처리하지 않았습니다. 상태를 다시 확인할 수 있습니다.';
                return;
            }
            reportMessage.value = reportErrorMessage(error);
        })
        .finally(() => {
            reportPolling = false;
        });
}

async function loadReport(signal) {
    try {
        const state = await api.getStylingReport(route.params.id, { signal });
        if (signal.aborted) return;
        reportResponse.value = state;
        reportMessage.value = '';
        if (state.status === 'PENDING' || state.status === 'PROCESSING') {
            beginReportPolling(signal);
        }
    } catch (error) {
        if (error.name === 'AbortError') return;
        if (error.status === 404 && error.code === 'STYLING_REPORT_NOT_FOUND') {
            reportResponse.value = null;
            reportMessage.value = '';
            return;
        }
        throw error;
    }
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
    reportMessage.value = '';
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
        if (report.value && data.status === 'COMPLETED') await loadReport(signal);
    } catch (e) {
        if (e.name === 'AbortError') return;
        if (e.status === 401) {
            shop.clear();
            await router.replace({ path: '/login', query: { next: route.fullPath } });
        } else if (report.value && response.value) {
            reportMessage.value = reportErrorMessage(e);
        } else message.value = e.message || '피팅 결과를 불러오지 못했습니다.';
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
    } catch (e) {
        message.value = e.message;
    }
}
async function requestReport() {
    if (reportRequesting.value) return;
    reportRequesting.value = true;
    reportMessage.value = '';
    try {
        const receipt = await api.createStylingReport(route.params.id, {
            signal: controller?.signal,
        });
        if (controller?.signal.aborted) return;
        reportResponse.value = receipt;
        const signal = controller?.signal || new AbortController().signal;
        if (receipt.status === 'COMPLETED') await loadReport(signal);
        else beginReportPolling(signal);
    } catch (error) {
        if (error.name === 'AbortError') return;
        if (error.status === 401) {
            await redirectIfUnauthorized(error);
            return;
        }
        reportMessage.value = reportErrorMessage(error);
    } finally {
        reportRequesting.value = false;
    }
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
watch(() => [route.params.id, report.value], load, { immediate: true });
watch(
    () => shop.member?.memberId,
    (memberId, previousId) => {
        if (previousId === undefined || memberId === previousId) return;
        controller?.abort();
        response.value = null;
        outfitCartOpen.value = false;
        reportResponse.value = null;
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
                    <p v-if="!report">{{ result.report }}</p>
                    <div v-if="report" class="aa-report-sections">
                        <p class="notice">
                            Mock 미리보기는 스타일링 분석 결과를 생성하거나 대신 표시하지 않습니다.
                        </p>
                    </div>
                </div>
                <div class="stack">
                    <button class="btn btn-primary" @click="result.saved = !result.saved">
                        {{ result.saved ? '보관 해제' : '코디 저장' }}</button><RouterLink
                        class="btn"
                        :to="'/fitting/results/' + result.id + '/report'"
                        >스타일링 리포트 보기</RouterLink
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
                <h2>{{ report ? '스타일링 리포트' : '선택한 코디' }}</h2>
                <div v-for="item in response.products" :key="item.productId" class="aa-item-row">
                    <img :src="item.imageUrl" :alt="item.productName" />
                    <div>
                        <strong>{{ item.productName }}</strong><span
                            >{{ Number(item.price).toLocaleString() }}원</span
                        >
                    </div>
                </div>
                <div class="stack">
                    <button class="btn btn-primary" type="button" @click="outfitCartOpen = true">
                        착장 장바구니 담기
                    </button>
                    <button class="btn btn-primary" :disabled="saveRequesting" @click="toggleSaved">
                        {{
                            saveRequesting
                                ? '저장 중…'
                                : response.isSaved
                                  ? '보관 해제'
                                  : '코디 저장'
                        }}
                    </button>
                    <RouterLink class="btn btn-primary" to="/fitting/closet">착장 보관함</RouterLink
                    ><RouterLink class="btn" to="/fitting">새 피팅 요청</RouterLink>
                </div>
                <p v-if="saveMessage" class="error-text" role="alert">{{ saveMessage }}</p>
                <RouterLink
                    v-if="!report"
                    class="btn aa-report-link"
                    :to="`/fitting/results/${response.fittingId}/report`"
                >
                    스타일링 리포트 보기
                </RouterLink>
                <section
                    v-if="report"
                    class="aa-report-summary aa-styling-report"
                    aria-live="polite"
                >
                    <template v-if="reportStatus === 'COMPLETED'">
                        <p class="eyebrow">
                            {{
                                reportResponse.analysisType === 'GENERAL'
                                    ? 'GENERAL GUIDE'
                                    : 'PERSONALIZED REPORT'
                            }}
                        </p>
                        <h3 class="aa-report-heading">스타일링 분석</h3>
                        <p v-if="reportResponse.summary">{{ reportResponse.summary }}</p>
                        <article
                            v-for="analysis in reportResponse.productAnalyses || []"
                            :key="analysis.productId"
                            class="aa-report-product"
                        >
                            <h3>
                                {{
                                    response.products.find(
                                        (product) => product.productId === analysis.productId,
                                    )?.productName || `상품 ${analysis.productId}`
                                }}
                            </h3>
                            <p v-if="analysis.suitabilityReason">
                                {{ analysis.suitabilityReason }}
                            </p>
                            <div v-if="analysis.designElements?.length">
                                <strong>디자인 요소</strong>
                                <ul>
                                    <li
                                        v-for="(element, index) in analysis.designElements"
                                        :key="index"
                                    >
                                        {{ element }}
                                    </li>
                                </ul>
                            </div>
                            <div v-if="analysis.considerations?.length">
                                <strong>고려 사항</strong>
                                <ul>
                                    <li
                                        v-for="(consideration, index) in analysis.considerations"
                                        :key="index"
                                    >
                                        {{ consideration }}
                                    </li>
                                </ul>
                            </div>
                        </article>
                        <div v-if="reportResponse.stylingTips?.length" class="aa-report-list">
                            <h3>스타일링 팁</h3>
                            <ul>
                                <li v-for="(tip, index) in reportResponse.stylingTips" :key="index">
                                    {{ tip }}
                                </li>
                            </ul>
                        </div>
                        <div
                            v-if="reportResponse.alternativeSuggestions?.length"
                            class="aa-report-list"
                        >
                            <h3>대체 제안</h3>
                            <ul>
                                <li
                                    v-for="(
                                        suggestion, index
                                    ) in reportResponse.alternativeSuggestions"
                                    :key="index"
                                >
                                    {{ suggestion }}
                                </li>
                            </ul>
                        </div>
                        <p class="tiny">
                            리포트 {{ reportResponse.reportVersion || '' }} · 모델
                            {{ reportResponse.modelVersion || '정보 없음' }}
                        </p>
                    </template>
                    <template
                        v-else-if="reportStatus === 'PENDING' || reportStatus === 'PROCESSING'"
                    >
                        <p class="eyebrow">{{ reportStatus }}</p>
                        <h3>스타일링 리포트를 준비하고 있습니다.</h3>
                        <p>화면을 나갔다 돌아와도 저장된 리포트 상태를 다시 조회합니다.</p>
                        <p v-if="reportMessage" class="error-text" role="status">
                            {{ reportMessage }}
                        </p>
                        <button class="btn" :disabled="reportRequesting" @click="requestReport">
                            상태 다시 확인
                        </button>
                    </template>
                    <template v-else-if="reportStatus === 'FAILED'">
                        <h3>리포트 생성에 실패했습니다.</h3>
                        <p>
                            {{
                                reportErrorMessage({
                                    code: reportResponse.errorCode,
                                    message: '다시 요청해 주세요.',
                                })
                            }}
                        </p>
                        <small v-if="reportResponse.errorCode"
                            >오류 코드: {{ reportResponse.errorCode }}</small
                        >
                        <button
                            class="btn btn-primary"
                            :disabled="reportRequesting"
                            @click="requestReport"
                        >
                            {{ reportRequesting ? '요청 중…' : '다시 요청' }}
                        </button>
                    </template>
                    <template v-else>
                        <h3>스타일링 리포트</h3>
                        <p>가상 피팅 결과와 체형 정보를 바탕으로 분석을 요청할 수 있습니다.</p>
                        <p v-if="reportMessage" class="error-text" role="alert">
                            {{ reportMessage }}
                        </p>
                        <button
                            class="btn btn-primary"
                            :disabled="reportRequesting"
                            @click="requestReport"
                        >
                            {{ reportRequesting ? '요청 중…' : '리포트 생성' }}
                        </button>
                    </template>
                </section>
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
</template>
