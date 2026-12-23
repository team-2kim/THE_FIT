<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { shouldShowBackToTop } from '../back-to-top.js';

const route = useRoute();
const visible = ref(false);
const hiddenRoute = computed(
    () =>
        Boolean(route.meta.paymentFlow) ||
        route.path === '/checkout' ||
        route.path.startsWith('/payment/'),
);

let frame = null;

function updateVisibility() {
    visible.value = shouldShowBackToTop(window.scrollY);
}

function onScroll() {
    if (frame !== null) return;
    frame = window.requestAnimationFrame(() => {
        frame = null;
        updateVisibility();
    });
}

function scrollToTop() {
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    window.scrollTo({ top: 0, behavior: reducedMotion ? 'auto' : 'smooth' });
}

watch(
    () => route.fullPath,
    () => {
        if (frame !== null) {
            window.cancelAnimationFrame(frame);
            frame = null;
        }
        updateVisibility();
    },
);

onMounted(() => {
    window.addEventListener('scroll', onScroll, { passive: true });
    updateVisibility();
});

onBeforeUnmount(() => {
    window.removeEventListener('scroll', onScroll);
    if (frame !== null) window.cancelAnimationFrame(frame);
});
</script>

<template>
    <Transition name="back-to-top">
        <button
            v-if="visible && !hiddenRoute"
            class="back-to-top"
            type="button"
            aria-label="맨 위로 이동"
            @click="scrollToTop"
        >
            <svg viewBox="0 0 24 24" aria-hidden="true" fill="none">
                <path
                    d="M12 19V5m0 0L5.5 11.5M12 5l6.5 6.5"
                    stroke="currentColor"
                    stroke-width="1.7"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                />
            </svg>
        </button>
    </Transition>
</template>
