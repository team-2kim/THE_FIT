<script setup>
import { computed, ref, onMounted, onUnmounted } from 'vue';
import { useShop } from '../store.js';
import { api, isMock } from '../api/index.js';
import PageHead from '../components/PageHead.vue';
import AccountLayout from '../components/AccountLayout.vue';
const s = useShop(),
    error = ref(''),
    busy = ref(false);
const labels = {
        PENDING: '분석 대기',
        PROCESSING: '분석 중',
        COMPLETED: '분석 완료',
        INCONCLUSIVE: '판정 보류',
        FAILED: '분석 실패',
    },
    types = { STRAIGHT: '스트레이트', WAVE: '웨이브', NATURAL: '내추럴' };
const activeType = computed(() => s.profile?.fittingBodyType || s.profile?.bodyType);
const resultLabel = computed(() => {
    if (s.profile?.selectedFittingType) return '내가 선택한 피팅 유형';
    if (s.profile?.recommendedBodyType) return '추천 유형';
    if (activeType.value) return '대표 유형';
    if (s.profile?.candidateBodyTypes?.length) return '피팅 유형 선택';
    return labels[s.profile?.analysisStatus];
});
const fittingOptions = computed(() =>
    s.profile?.recommendedBodyType ? Object.keys(types) : s.profile?.candidateBodyTypes || [],
);
const analyzedAtFormatter = new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Seoul',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
});
const analyzedAtLabel = computed(() => {
    const timestamp = s.profile?.analyzedAt;
    if (!timestamp) return '—';

    const hasOffset = /(?:Z|[+-]\d{2}:?\d{2})$/i.test(timestamp);
    const date = new Date(hasOffset ? timestamp : timestamp + 'Z');
    return Number.isNaN(date.getTime()) ? '—' : analyzedAtFormatter.format(date);
});
let timer;
async function selectFittingType(type) {
    if (busy.value) return;
    busy.value = true;
    error.value = '';
    try {
        s.profile = await api.selectFittingType(type);
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
    }
}
async function refresh() {
    if (busy.value) return;
    busy.value = true;
    try {
        s.profile = await api.profile();
        error.value = '';
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
    }
}
async function simulate(status) {
    try {
        s.profile = await api.simulateAnalysis(status);
    } catch (e) {
        error.value = e.message;
    }
}
onMounted(() => {
    refresh();
    if (!isMock)
        timer = setInterval(() => {
            if (['PENDING', 'PROCESSING'].includes(s.profile?.analysisStatus)) refresh();
        }, 3000);
});
onUnmounted(() => clearInterval(timer));
</script>
<template>
    <PageHead
        eyebrow="PERSONAL PROFILE"
        title="My body profile"
        subtitle="설문을 통해 알아본 나의 체형"
    />
    <AccountLayout>
        <div v-if="!s.profile" class="empty-state">
            <h2>아직 체형 프로필이 없어요.</h2>
            <RouterLink class="btn btn-primary" to="/survey">설문 시작</RouterLink>
        </div>
        <div v-else class="aa-body-result">
            <section class="aa-profile-hero">
                <p class="eyebrow">YOUR BODY TYPE</p>
                <span class="badge">{{ resultLabel }}</span>
                <div class="aa-silhouette">
                    <svg viewBox="0 0 100 160" fill="none" stroke="currentColor" stroke-width="1.3">
                        <circle cx="50" cy="17" r="12" />
                        <path
                            d="M44 29v8L25 44 15 83l8 4 15-29 1 25-9 30 8 44h9l3-42 3 42h9l8-44-9-30 1-25 15 29 8-4-10-39-19-7v-8"
                        />
                    </svg>
                </div>
                <h2>{{ types[activeType] || resultLabel }}</h2>
                <p class="aa-profile-english">{{ activeType || '—' }}</p>
            </section>
            <section class="aa-profile-detail">
                <span v-if="s.profile.analysisStatus === 'PROCESSING'" class="spinner" />
                <h3>{{ resultLabel }}</h3>
                <p class="muted">
                    {{ s.profile.analysisText || '분석 상태에 따라 결과가 표시됩니다.' }}
                </p>
                <div v-if="fittingOptions.length" class="button-row">
                    <button
                        v-for="type in fittingOptions"
                        :key="type"
                        class="btn"
                        :class="{ 'btn-primary': type === activeType }"
                        :aria-pressed="type === activeType"
                        :disabled="busy"
                        @click="selectFittingType(type)"
                    >
                        {{ types[type] }}
                    </button>
                </div>
                <dl class="aa-profile-dl">
                    <div>
                        <dt>분석 일시</dt>
                        <dd>{{ analyzedAtLabel }}</dd>
                    </div>
                </dl>
                <div class="button-row">
                    <button class="btn" :disabled="busy" @click="refresh">상태 새로고침</button
                    ><RouterLink class="btn" to="/survey">설문 다시 하기</RouterLink
                    ><RouterLink class="btn btn-primary" to="/photo">전신사진 관리</RouterLink>
                </div>
                <div v-if="isMock" class="panel section">
                    <p class="help">개발용 상태 전환 (실제 분석 아님)</p>
                    <div class="button-row">
                        <button
                            v-for="st in ['PROCESSING', 'COMPLETED', 'INCONCLUSIVE', 'FAILED']"
                            :key="st"
                            class="btn btn-small"
                            @click="simulate(st)"
                        >
                            {{ labels[st] }}
                        </button>
                    </div>
                </div>
            </section>
        </div>
        <p class="error-text">{{ error }}</p>
    </AccountLayout>
</template>
