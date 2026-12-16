<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { usePreview } from '../previewStore.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';

const p = usePreview();
const s = useShop();
const route = useRoute();
const router = useRouter();
const d = p.ensure();
const state = ref(isMock ? 'processing' : 'loading');
const latest = ref(null);
const failure = ref('');
const waitingLong = ref(false);
const job = computed(() => d.pending);
const owner = s.member?.memberId;
let timer;
let controller;
let startedAt = Date.now();
const pendingKey = `the-fit-virtual-fitting:${owner}`;

function startMock(force = false) {
    clearTimeout(timer);
    if (!job.value) {
        state.value = 'missing';
        return;
    }
    state.value = 'processing';
    timer = setTimeout(() => {
        if (s.member?.memberId !== owner) return;
        const current = job.value;
        if (!current) {
            state.value = 'missing';
            return;
        }
        if (!force && ['failure', 'timeout', 'quota'].includes(current.scenario)) {
            state.value = current.scenario;
            return;
        }
        if (current.scenario === 'partial' && !force) {
            state.value = 'partial';
            return;
        }
        finishMock(current.items);
    }, 900);
}
function finishMock(items) {
    const current = job.value;
    if (!current) return;
    const result = p.result(items, current.originalUrl);
    d.pending = null;
    router.replace('/fitting/results/' + result.id);
}
function backMock() {
    if (job.value?.originalUrl?.startsWith('blob:')) URL.revokeObjectURL(job.value.originalUrl);
    d.pending = null;
    router.push('/fitting');
}

function readPending() {
    try {
        return JSON.parse(sessionStorage.getItem(pendingKey) || 'null');
    } catch {
        return null;
    }
}
async function poll() {
    if (!owner || s.member?.memberId !== owner) return;
    const fittingId = route.query.fittingId || readPending()?.fittingId;
    if (!fittingId) {
        state.value = 'missing';
        return;
    }
    const pending = readPending();
    startedAt = pending?.startedAt || Date.now();
    if (Date.now() - startedAt > 10 * 60 * 1000) {
        waitingLong.value = true;
        state.value = 'waiting';
        return;
    }
    state.value = 'processing';
    failure.value = '';
    controller = new AbortController();
    try {
        latest.value = await api.getVirtualFitting(fittingId, { signal: controller.signal });
        if (latest.value.status === 'COMPLETED') {
            sessionStorage.removeItem(pendingKey);
            await router.replace(`/fitting/results/${latest.value.fittingId}`);
            return;
        }
        if (latest.value.status === 'FAILED') {
            sessionStorage.removeItem(pendingKey);
            state.value = 'failed';
            return;
        }
        if (!['PENDING', 'PROCESSING'].includes(latest.value.status)) {
            state.value = 'failed';
            failure.value = '서버에서 알 수 없는 피팅 상태를 반환했습니다.';
            return;
        }
        state.value = latest.value.status.toLowerCase();
        timer = setTimeout(poll, 2500);
    } catch (e) {
        if (e.name === 'AbortError') return;
        if (e.status === 401) {
            s.clear();
            await router.replace({ path: '/login', query: { next: route.fullPath } });
            return;
        }
        failure.value = e.message || '상태를 불러오지 못했습니다.';
        state.value = 'error';
    }
}
function resume() {
    const pending = readPending();
    if (pending) {
        pending.startedAt = Date.now();
        sessionStorage.setItem(pendingKey, JSON.stringify(pending));
    }
    waitingLong.value = false;
    poll();
}
function retry() {
    if (isMock) startMock(true);
    else router.replace('/fitting');
}
function showError(code) {
    const known = {
        VIRTUAL_FITTING_AI_UNAVAILABLE: 'AI 서버에 연결할 수 없습니다.',
        VIRTUAL_FITTING_TIMEOUT: 'AI 처리 시간이 초과되었습니다.',
        VIRTUAL_FITTING_AI_FAILED: 'AI가 피팅 이미지를 생성하지 못했습니다.',
        INVALID_AI_RESPONSE: 'AI 응답을 확인할 수 없습니다.',
    };
    return known[code] || '피팅 처리가 실패했습니다. 잠시 후 새 요청을 시도해 주세요.';
}
onMounted(() => (isMock ? startMock() : poll()));
onUnmounted(() => {
    clearTimeout(timer);
    controller?.abort();
});
const labels = {
    failure: '피팅을 완료하지 못했어요.',
    timeout: '응답 시간이 초과되었어요.',
    quota: '이용 한도 도달 화면 예시',
    missing: '진행 중인 피팅이 없습니다.',
    partial: '일부 단계 완료 화면 예시',
};
</script>
<template>
    <template v-if="!isMock">
        <PageHead
            eyebrow="AI FITTING"
            title="가상 피팅 처리 상태"
            subtitle="서버 작업이 완료되면 결과 화면으로 이동합니다."
        />
        <div
            v-if="['loading', 'pending', 'processing'].includes(state)"
            class="empty-state"
            role="status"
        >
            <span class="spinner" />
            <h2>{{ state === 'pending' ? '요청 대기 중' : '가상 피팅을 처리하고 있어요' }}</h2>
            <p>이 화면을 다시 열면 저장된 요청 상태부터 확인합니다.</p>
        </div>
        <div v-else-if="state === 'waiting'" class="empty-state">
            <h2>처리가 예상보다 오래 걸리고 있습니다.</h2>
            <p>요청 실패로 처리하지 않았습니다. 서버 상태를 다시 확인할 수 있습니다.</p>
            <button class="btn btn-primary" @click="resume">상태 다시 확인</button>
        </div>
        <div v-else-if="state === 'failed'" class="empty-state">
            <h2>가상 피팅을 완료하지 못했습니다.</h2>
            <p>
                {{ showError(latest?.errorCode) }}
                <span v-if="latest?.errorCode">({{ latest.errorCode }})</span>
            </p>
            <button class="btn btn-primary" @click="retry">새 피팅 요청</button>
        </div>
        <div v-else-if="state === 'error'" class="empty-state">
            <h2>상태를 확인하지 못했습니다.</h2>
            <p>{{ failure }}</p>
            <button class="btn btn-primary" @click="poll">다시 확인</button
            ><RouterLink class="btn" to="/fitting">피팅룸</RouterLink>
        </div>
        <div v-else class="empty-state">
            <h2>진행 중인 피팅이 없습니다.</h2>
            <RouterLink class="btn btn-primary" to="/fitting">피팅룸으로 이동</RouterLink>
        </div>
    </template>
    <template v-else>
        <PageHead
            eyebrow="AI FITTING"
            title="새로운 스타일을 입혀보는 중"
            subtitle="개발용 Mock 상태를 확인합니다. 실제 AI 호출은 하지 않습니다."
        />
        <div v-if="state === 'processing' && job" class="aa-processing-layout">
            <div class="aa-processing-image">
                <img :src="job.originalUrl" alt="원본 사진" />
                <div class="aa-processing-overlay">
                    <span class="spinner" /><strong>가상 착용 이미지를 준비하고 있어요</strong
                    ><span>MOCK PROCESSING</span>
                </div>
            </div>
            <section class="aa-processing-detail">
                <h2>Creating your fit.</h2>
                <ol class="aa-task-list">
                    <li class="is-done">01 · 원본 사진 및 상품 확인</li>
                    <li class="is-active">02 · 샘플 이미지 생성 상태</li>
                    <li>03 · 결과 화면 구성</li>
                </ol>
                <button class="btn" @click="backMock">취소하고 피팅룸으로</button>
            </section>
        </div>
        <div v-else class="empty-state">
            <h2>{{ labels[state] }}</h2>
            <p>실제 오류나 이용량이 아닌 화면 상태 테스트입니다.</p>
            <div class="button-row">
                <button
                    v-if="['failure', 'timeout', 'partial'].includes(state)"
                    class="btn btn-primary"
                    @click="startMock(true)"
                >
                    다시 시도</button
                ><button
                    v-if="state === 'partial' && job"
                    class="btn"
                    @click="finishMock(job.items.slice(0, 1))"
                >
                    샘플 일부 결과 보기</button
                ><button class="btn" @click="backMock">피팅룸으로</button>
            </div>
        </div>
    </template>
</template>
