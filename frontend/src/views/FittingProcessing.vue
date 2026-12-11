<script setup>
import { ref, onMounted, onUnmounted, computed } from 'vue';
import { useRouter } from 'vue-router';
import { usePreview } from '../previewStore.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
const p = usePreview(),
    s = useShop(),
    router = useRouter(),
    d = p.ensure(),
    state = ref('processing'),
    job = computed(() => d.pending),
    owner = s.member.memberId;
let timer;
function start(force = false) {
    clearTimeout(timer);
    if (!job.value) {
        state.value = 'missing';
        return;
    }
    state.value = 'processing';
    timer = setTimeout(() => {
        if (s.member?.memberId !== owner) return;
        const j = job.value;
        if (!j) {
            state.value = 'missing';
            return;
        }
        if (!force && ['failure', 'timeout', 'quota'].includes(j.scenario)) {
            state.value = j.scenario;
            return;
        }
        if (j.scenario === 'partial' && !force) {
            state.value = 'partial';
            return;
        }
        finish(j.items);
    }, 900);
}
function finish(items) {
    const j = job.value;
    if (!j) return;
    const r = p.result(items, j.originalUrl);
    d.pending = null;
    router.replace('/fitting/results/' + r.id);
}
function back() {
    if (job.value?.originalUrl?.startsWith('blob:')) URL.revokeObjectURL(job.value.originalUrl);
    d.pending = null;
    router.push('/fitting');
}
onMounted(() => start());
onUnmounted(() => clearTimeout(timer));
const labels = {
    failure: '피팅을 완료하지 못했어요.',
    timeout: '응답 시간이 초과되었어요.',
    quota: '이용 한도 도달 화면 예시',
    missing: '진행 중인 피팅이 없습니다.',
    partial: '일부 단계 완료 화면 예시',
};
</script>
<template>
    <PageHead
        eyebrow="AI FITTING"
        title="새로운 스타일을 입혀보는 중"
        subtitle="가상피팅 요청과 처리 상태를 확인합니다. 실제 AI 호출은 하지 않습니다."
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
            <button class="btn" @click="back">취소하고 피팅룸으로</button>
        </section>
    </div>
    <div v-else class="empty-state">
        <h2>{{ labels[state] }}</h2>
        <p>실제 오류나 이용량이 아닌 화면 상태 테스트입니다.</p>
        <div class="button-row">
            <button
                v-if="['failure', 'timeout', 'partial'].includes(state)"
                class="btn btn-primary"
                @click="start(true)"
            >
                다시 시도</button
            ><button
                v-if="state === 'partial' && job"
                class="btn"
                @click="finish(job.items.slice(0, 1))"
            >
                샘플 일부 결과 보기</button
            ><button class="btn" @click="back">피팅룸으로</button>
        </div>
    </div>
</template>
