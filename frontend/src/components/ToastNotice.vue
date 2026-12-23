<script setup>
import { onMounted, onUnmounted, ref } from 'vue';

const props = defineProps({
    message: { type: String, required: true },
    duration: { type: Number, default: 2500 },
});

const visible = ref(true);
let timer;

onMounted(() => {
    timer = window.setTimeout(() => {
        visible.value = false;
    }, props.duration);
});

onUnmounted(() => window.clearTimeout(timer));
</script>

<template>
    <Transition name="fitting-toast">
        <p v-if="visible" class="fitting-selection-toast" role="status" aria-live="polite">
            {{ message }}
        </p>
    </Transition>
</template>
