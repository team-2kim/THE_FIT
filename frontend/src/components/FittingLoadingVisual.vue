<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';

defineProps({
    mock: { type: Boolean, default: false },
});

const video = ref(null);
const mediaFailed = ref(false);
const reducedMotion = ref(
    typeof window !== 'undefined' &&
        window.matchMedia?.('(prefers-reduced-motion: reduce)').matches === true,
);
let motionPreference;

async function playVideo() {
    await nextTick();
    const element = video.value;
    if (!element || reducedMotion.value || mediaFailed.value) return;
    element.muted = true;
    try {
        await element.play();
    } catch {
        mediaFailed.value = true;
    }
}

function onMotionPreferenceChange(event) {
    reducedMotion.value = event.matches;
}

watch(reducedMotion, (isReduced) => {
    if (isReduced) video.value?.pause();
    else void playVideo();
});

onMounted(() => {
    motionPreference = window.matchMedia?.('(prefers-reduced-motion: reduce)');
    if (motionPreference) {
        reducedMotion.value = motionPreference.matches;
        if (motionPreference.addEventListener)
            motionPreference.addEventListener('change', onMotionPreferenceChange);
        else motionPreference.addListener?.(onMotionPreferenceChange);
    }
    if (!reducedMotion.value) void playVideo();
});

onBeforeUnmount(() => {
    if (motionPreference?.removeEventListener)
        motionPreference.removeEventListener('change', onMotionPreferenceChange);
    else motionPreference?.removeListener?.(onMotionPreferenceChange);
    if (video.value) {
        video.value.pause();
        video.value.removeAttribute('src');
        video.value.load();
    }
});
</script>

<template>
    <section class="fitting-loading-visual" role="status" aria-live="polite">
        <p class="eyebrow">AI VIRTUAL FITTING</p>
        <div class="fitting-loading-media" aria-hidden="true">
            <video
                v-if="!reducedMotion && !mediaFailed"
                ref="video"
                src="/videos/blush-fit.mp4"
                autoplay
                muted
                loop
                playsinline
                preload="auto"
                @error="mediaFailed = true"
            />
            <span v-else class="fitting-loading-mark">
                <span></span><span></span><span></span>
            </span>
        </div>
        <h1>당신만의 핏을 완성하고 있어요</h1>
        <p>선택한 아이템을 입혀보고 있어요. 잠시만 기다려 주세요.</p>
        <p v-if="mock" class="fitting-loading-mock-note">
            개발용 Mock 상태입니다. 실제 AI 서버는 호출하지 않습니다.
        </p>
    </section>
</template>
