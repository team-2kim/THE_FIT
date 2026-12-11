<script setup>
import { ref, onMounted, onUnmounted } from 'vue';
import { useShop } from '../store.js';
import { api, isMock } from '../api/index.js';
import PageHead from '../components/PageHead.vue';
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
let timer;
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
    <div v-if="!s.profile" class="empty-state">
        <h2>아직 체형 프로필이 없어요.</h2>
        <RouterLink class="btn btn-primary" to="/survey">설문 시작</RouterLink>
    </div>
    <div v-else class="aa-body-result">
        <section class="aa-profile-hero">
            <p class="eyebrow">YOUR BODY TYPE</p>
            <span class="badge">{{ labels[s.profile.analysisStatus] }}</span>
            <div class="aa-silhouette">
                <svg viewBox="0 0 100 160" fill="none" stroke="currentColor" stroke-width="1.3">
                    <circle cx="50" cy="17" r="12" />
                    <path
                        d="M44 29v8L25 44 15 83l8 4 15-29 1 25-9 30 8 44h9l3-42 3 42h9l8-44-9-30 1-25 15 29 8-4-10-39-19-7v-8"
                    />
                </svg>
            </div>
            <h2>{{ types[s.profile.bodyType] || '유형 미확정' }}</h2>
            <p class="aa-profile-english">{{ s.profile.bodyType || '—' }}</p>
        </section>
        <section class="aa-profile-detail">
            <span v-if="s.profile.analysisStatus === 'PROCESSING'" class="spinner" />
            <h3>{{ labels[s.profile.analysisStatus] }}</h3>
            <p class="muted">
                {{ s.profile.analysisText || '분석 상태에 따라 결과가 표시됩니다.' }}
            </p>
            <div class="row wrap aa-tag-row">
                <span v-for="tag in s.profile.bodyTags || []" :key="tag" class="badge">{{
                    tag
                }}</span>
            </div>
            <dl class="aa-profile-dl">
                <div>
                    <dt>설문 버전</dt>
                    <dd>{{ s.profile.surveyVersion }}</dd>
                </div>
                <div>
                    <dt>판정 버전</dt>
                    <dd>{{ s.profile.classificationVersion || '—' }}</dd>
                </div>
                <div>
                    <dt>분석 일시</dt>
                    <dd>{{ s.profile.analyzedAt || '—' }}</dd>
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
</template>
