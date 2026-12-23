<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { api } from '../api/index.js';
import { pollStylingReport, StylingReportPollingTimeoutError } from '../styling-report-poller.js';
import {
    hasUnresolvedStylingReportAttempt,
    resolveStylingReport,
} from '../styling-report-domain.js';

const props = defineProps({
    open: { type: Boolean, default: false },
    fittingId: { type: [Number, String], default: null },
    memberId: { type: [Number, String], default: null },
    imageUrl: { type: String, default: '' },
    products: { type: Array, default: () => [] },
    mock: { type: Boolean, default: false },
});

const emit = defineEmits(['close', 'state', 'busy', 'unauthorized', 'image-error']);
const report = ref(null);
const mode = ref('idle');
const message = ref('');
const requestActive = ref(false);
const imageUnavailable = ref(false);
const closeButton = ref(null);
const reportStatus = computed(() => report.value?.status || '');
const isWorking = computed(() => requestActive.value);
let controller;
let generation = 0;
let focusBeforeOpen = null;
let priorOverflow = '';

const errorMessages = {
    BODY_PROFILE_NOT_FOUND:
        '체형 프로필을 찾을 수 없습니다. 프로필을 확인한 뒤 다시 시도해 주세요.',
    BODY_PROFILE_NOT_READY: '체형 분석이 완료된 뒤 스타일링 리포트를 요청할 수 있습니다.',
    INVALID_BODY_PROFILE: '체형 분석 정보를 확인할 수 없습니다. 프로필을 확인해 주세요.',
    INVALID_PRODUCT_DATA: '선택한 상품 정보를 분석할 수 없습니다.',
    STYLING_REPORT_QUEUE_FULL: '리포트 요청이 많습니다. 잠시 후 다시 시도해 주세요.',
    STYLING_REPORT_UNAVAILABLE: '지금은 리포트를 생성할 수 없습니다. 잠시 후 다시 시도해 주세요.',
    VIRTUAL_FITTING_NOT_COMPLETED: '가상 피팅이 완료된 뒤 리포트를 요청할 수 있습니다.',
};

function currentRun(run, signal) {
    return props.open && generation === run && !signal.aborted;
}

function setReport(state) {
    report.value = state;
    emit('state', state?.status || '');
}

function displayError(error) {
    return (
        errorMessages[error?.code] ||
        (error?.status >= 500
            ? '리포트를 불러오지 못했습니다. 잠시 후 다시 확인해 주세요.'
            : error?.message || '스타일링 리포트를 불러오지 못했습니다.')
    );
}

async function load({ allowCreateWhenMissing = false, retryFailed = false } = {}) {
    if (isWorking.value || props.mock || props.memberId == null || props.fittingId == null) return;
    controller?.abort();
    controller = new AbortController();
    const activeController = controller;
    const signal = activeController.signal;
    const run = ++generation;
    const fittingId = props.fittingId;
    const memberId = props.memberId;
    message.value = '';
    mode.value = 'loading';
    requestActive.value = true;
    emit('busy', true);

    const read = ({ signal: requestSignal }) =>
        api.getStylingReport(fittingId, { signal: requestSignal });
    const create = ({ signal: requestSignal }) =>
        api.createStylingReport(fittingId, { signal: requestSignal });

    try {
        const resolved = await resolveStylingReport({
            memberId,
            fittingId,
            read,
            create,
            signal,
            allowCreateWhenMissing,
            retryFailed,
        });
        if (!currentRun(run, signal)) return;

        if (resolved.unresolved) {
            setReport(null);
            mode.value = 'uncertain';
            message.value =
                '이전 생성 요청의 응답을 확인하지 못했습니다. 상태를 먼저 확인해 주세요.';
            return;
        }
        if (!resolved.state) {
            setReport(null);
            mode.value = 'missing';
            message.value = '아직 생성된 리포트가 없습니다.';
            return;
        }

        setReport(resolved.state);
        if (resolved.state.status === 'PENDING' || resolved.state.status === 'PROCESSING') {
            mode.value = 'processing';
            try {
                const finalState = await pollStylingReport({
                    read,
                    signal,
                    onUpdate: (state) => {
                        if (currentRun(run, signal)) setReport(state);
                    },
                });
                if (!currentRun(run, signal)) return;
                setReport(finalState);
                mode.value = finalState.status === 'FAILED' ? 'failed' : 'complete';
            } catch (error) {
                if (error.name === 'AbortError') return;
                if (error.status === 401) {
                    emit('unauthorized', error);
                    mode.value = 'error';
                    return;
                }
                if (error instanceof StylingReportPollingTimeoutError) {
                    message.value = '분석이 계속 진행 중입니다. 상태를 다시 확인할 수 있습니다.';
                } else {
                    message.value = displayError(error);
                }
                mode.value = report.value?.status === 'FAILED' ? 'failed' : 'processing';
            }
        } else {
            mode.value = resolved.state.status === 'FAILED' ? 'failed' : 'complete';
        }
    } catch (error) {
        if (error.name === 'AbortError' || !currentRun(run, signal)) return;
        if (error.status === 401) {
            emit('unauthorized', error);
            return;
        }
        message.value = displayError(error);
        mode.value = 'error';
    } finally {
        if (generation === run) {
            requestActive.value = false;
            emit('busy', false);
        }
    }
}

function checkStatus() {
    void load({ allowCreateWhenMissing: false });
}

function retry() {
    void load({ allowCreateWhenMissing: true, retryFailed: true });
}

function productName(productId) {
    return (
        props.products.find((product) => String(product.productId) === String(productId))
            ?.productName || `상품 ${productId}`
    );
}

function close() {
    emit('close');
}

function trapFocus(event) {
    const dialog = event.currentTarget;
    const focusable = [
        ...dialog.querySelectorAll(
            'button:not(:disabled), a[href], [tabindex]:not([tabindex="-1"])',
        ),
    ].filter((element) => element.getClientRects().length > 0);
    if (!focusable.length) {
        event.preventDefault();
        dialog.focus();
        return;
    }
    const first = focusable[0];
    const last = focusable.at(-1);
    if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
    }
}

function imageFailed() {
    if (imageUnavailable.value) return;
    imageUnavailable.value = true;
    emit('image-error');
}

watch(
    () => props.imageUrl,
    () => {
        imageUnavailable.value = false;
    },
);

watch(
    () => [props.open, props.fittingId, props.memberId, props.mock],
    async ([open, fittingId, memberId, mock], previous) => {
        const wasOpen = Boolean(previous?.[0]);
        if (!open) {
            controller?.abort();
            generation++;
            requestActive.value = false;
            emit('busy', false);
            if (wasOpen) {
                document.body.style.overflow = priorOverflow;
                await nextTick();
                if (focusBeforeOpen?.isConnected) focusBeforeOpen.focus();
                focusBeforeOpen = null;
            }
            return;
        }

        const targetChanged =
            wasOpen &&
            (previous?.[1] !== fittingId || previous?.[2] !== memberId || previous?.[3] !== mock);
        if (targetChanged) {
            controller?.abort();
            generation++;
            requestActive.value = false;
            mode.value = 'idle';
        }

        if (!wasOpen) {
            focusBeforeOpen = document.activeElement;
            priorOverflow = document.body.style.overflow;
            document.body.style.overflow = 'hidden';
        }
        await nextTick();
        closeButton.value?.focus();

        if (!wasOpen || targetChanged) {
            setReport(null);
            message.value = '';
            if (mock) {
                mode.value = 'mock';
                emit('busy', false);
                return;
            }
            if (memberId == null || fittingId == null) {
                mode.value = 'error';
                message.value = '로그인 후 본인의 피팅 결과에서 리포트를 확인할 수 있습니다.';
                return;
            }
            const unresolved = hasUnresolvedStylingReportAttempt(memberId, fittingId);
            void load({ allowCreateWhenMissing: !unresolved });
        }
    },
    { immediate: true },
);

onBeforeUnmount(() => {
    controller?.abort();
    if (props.open) document.body.style.overflow = priorOverflow;
});
</script>

<template>
    <Teleport to="body">
        <Transition name="styling-report-modal">
            <div
                v-if="open"
                class="styling-report-backdrop"
                role="presentation"
                @click.self="close"
            >
                <section
                    class="styling-report-dialog"
                    role="dialog"
                    aria-modal="true"
                    aria-labelledby="styling-report-title"
                    tabindex="-1"
                    @keydown.esc.stop.prevent="close"
                    @keydown.tab="trapFocus"
                >
                    <header class="styling-report-header">
                        <div>
                            <p class="eyebrow">AI STYLING REPORT</p>
                            <h2 id="styling-report-title">AI 스타일링 리포트</h2>
                            <p class="styling-report-intro">
                                가상 피팅 결과와 등록된 체형 정보를 바탕으로 분석합니다.
                            </p>
                        </div>
                        <button
                            ref="closeButton"
                            type="button"
                            class="styling-report-close"
                            aria-label="리포트 닫기"
                            @click="close"
                        >
                            <svg viewBox="0 0 24 24" aria-hidden="true" fill="none">
                                <path
                                    d="m6 6 12 12M18 6 6 18"
                                    stroke="currentColor"
                                    stroke-width="1.6"
                                    stroke-linecap="round"
                                />
                            </svg>
                        </button>
                    </header>

                    <div class="styling-report-body">
                        <aside class="styling-report-visual">
                            <div class="styling-report-image-frame">
                                <img
                                    v-if="imageUrl && !imageUnavailable"
                                    :src="imageUrl"
                                    alt="분석 대상 가상 피팅 결과"
                                    @error="imageFailed"
                                />
                                <div v-else class="styling-report-image-fallback" role="status">
                                    피팅 이미지를 불러올 수 없습니다.
                                </div>
                            </div>
                            <p class="styling-report-image-caption">YOUR VIRTUAL FIT</p>
                            <p v-if="report?.modelVersion" class="styling-report-model">
                                분석 모델 {{ report.modelVersion }}
                            </p>
                        </aside>

                        <div class="styling-report-content" aria-live="polite">
                            <template v-if="mode === 'mock'">
                                <p class="eyebrow">MOCK PREVIEW</p>
                                <h3>실제 AI 분석은 연결되지 않았습니다.</h3>
                                <p>
                                    화면 검증용 미리보기에서는 리포트를 생성하거나 실제 분석 결과를
                                    대신 표시하지 않습니다.
                                </p>
                            </template>
                            <template v-else-if="mode === 'loading' || mode === 'creating'">
                                <div class="styling-report-loading" role="status" aria-busy="true">
                                    <span class="styling-report-spinner" aria-hidden="true" />
                                    <p class="eyebrow">
                                        {{
                                            mode === 'creating'
                                                ? 'REQUESTING ANALYSIS'
                                                : 'ANALYZING'
                                        }}
                                    </p>
                                    <h3>AI가 착장의 스타일을 분석하고 있어요.</h3>
                                    <p>
                                        착장과 등록된 체형 정보를 확인하고 있습니다. 잠시만 기다려
                                        주세요.
                                    </p>
                                    <div class="styling-report-skeleton" aria-hidden="true">
                                        <i /><i /><i />
                                    </div>
                                </div>
                            </template>
                            <template v-else-if="mode === 'processing'">
                                <p class="eyebrow">{{ reportStatus || 'PROCESSING' }}</p>
                                <h3>스타일링 분석을 진행하고 있습니다.</h3>
                                <p>분석이 완료되면 결과가 이 화면에 표시됩니다.</p>
                                <p v-if="message" class="styling-report-error" role="status">
                                    {{ message }}
                                </p>
                                <button
                                    class="btn"
                                    type="button"
                                    :disabled="isWorking"
                                    @click="checkStatus"
                                >
                                    상태 다시 확인
                                </button>
                            </template>
                            <template v-else-if="mode === 'complete' && report">
                                <p class="eyebrow">
                                    {{
                                        report.analysisType === 'GENERAL'
                                            ? 'GENERAL GUIDE'
                                            : 'PERSONALIZED REPORT'
                                    }}
                                </p>
                                <h3 class="styling-report-section-title">스타일링 분석</h3>
                                <p v-if="report.summary" class="styling-report-copy">
                                    {{ report.summary }}
                                </p>
                                <section
                                    v-if="report.stylingTips?.length"
                                    class="styling-report-section"
                                >
                                    <h3>스타일링 팁</h3>
                                    <ul>
                                        <li v-for="(tip, index) in report.stylingTips" :key="index">
                                            {{ tip }}
                                        </li>
                                    </ul>
                                </section>
                                <article
                                    v-for="analysis in report.productAnalyses || []"
                                    :key="analysis.productId"
                                    class="styling-report-section"
                                >
                                    <h3>{{ productName(analysis.productId) }}</h3>
                                    <p
                                        v-if="analysis.suitabilityReason"
                                        class="styling-report-copy"
                                    >
                                        {{ analysis.suitabilityReason }}
                                    </p>
                                    <div
                                        v-if="analysis.designElements?.length"
                                        class="styling-report-subsection"
                                    >
                                        <h4>디자인 요소</h4>
                                        <ul>
                                            <li
                                                v-for="(element, index) in analysis.designElements"
                                                :key="index"
                                            >
                                                {{ element }}
                                            </li>
                                        </ul>
                                    </div>
                                    <div
                                        v-if="analysis.considerations?.length"
                                        class="styling-report-subsection"
                                    >
                                        <h4>고려 사항</h4>
                                        <ul>
                                            <li
                                                v-for="(item, index) in analysis.considerations"
                                                :key="index"
                                            >
                                                {{ item }}
                                            </li>
                                        </ul>
                                    </div>
                                </article>
                                <section
                                    v-if="report.alternativeSuggestions?.length"
                                    class="styling-report-section"
                                >
                                    <h3>대체 제안</h3>
                                    <ul>
                                        <li
                                            v-for="(
                                                suggestion, index
                                            ) in report.alternativeSuggestions"
                                            :key="index"
                                        >
                                            {{ suggestion }}
                                        </li>
                                    </ul>
                                </section>
                                <p class="styling-report-version">
                                    리포트 {{ report.reportVersion || '정보 없음' }} · 모델
                                    {{ report.modelVersion || '정보 없음' }}
                                </p>
                            </template>
                            <template v-else-if="mode === 'failed' || reportStatus === 'FAILED'">
                                <p class="eyebrow">ANALYSIS UNAVAILABLE</p>
                                <h3>리포트 생성에 실패했습니다.</h3>
                                <p class="styling-report-copy">
                                    {{
                                        errorMessages[report?.errorCode] ||
                                        '잠시 후 다시 요청해 주세요.'
                                    }}
                                </p>
                                <button
                                    class="btn btn-primary"
                                    type="button"
                                    :disabled="isWorking"
                                    @click="retry"
                                >
                                    다시 분석 요청
                                </button>
                            </template>
                            <template v-else-if="mode === 'uncertain'">
                                <p class="eyebrow">REQUEST STATUS</p>
                                <h3>리포트 요청 상태를 확인할 수 없습니다.</h3>
                                <p class="styling-report-copy">{{ message }}</p>
                                <div class="styling-report-actions">
                                    <button
                                        class="btn"
                                        type="button"
                                        :disabled="isWorking"
                                        @click="checkStatus"
                                    >
                                        상태 다시 확인
                                    </button>
                                    <button
                                        class="btn btn-primary"
                                        type="button"
                                        :disabled="isWorking"
                                        @click="retry"
                                    >
                                        요청 다시 시도
                                    </button>
                                </div>
                            </template>
                            <template v-else>
                                <p class="eyebrow">STYLING REPORT</p>
                                <h3>
                                    {{
                                        mode === 'missing'
                                            ? '아직 리포트가 없습니다.'
                                            : '리포트를 불러오지 못했습니다.'
                                    }}
                                </h3>
                                <p class="styling-report-copy" role="alert">
                                    {{ message || '리포트 상태를 다시 확인해 주세요.' }}
                                </p>
                                <div class="styling-report-actions">
                                    <button
                                        class="btn"
                                        type="button"
                                        :disabled="isWorking"
                                        @click="checkStatus"
                                    >
                                        상태 다시 확인
                                    </button>
                                    <button
                                        class="btn btn-primary"
                                        type="button"
                                        :disabled="isWorking"
                                        @click="retry"
                                    >
                                        AI 스타일링 리포트 요청
                                    </button>
                                </div>
                            </template>
                        </div>
                    </div>
                </section>
            </div>
        </Transition>
    </Teleport>
</template>
