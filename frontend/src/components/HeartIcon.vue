<script setup>
defineProps({
    active: { type: Boolean, default: false },
    size: { type: Number, default: 20 },
});
</script>

<template>
    <svg
        class="heart-icon"
        :class="{ 'heart-icon-active': active }"
        :width="size"
        :height="size"
        viewBox="0 0 24 24"
        :fill="active ? 'currentColor' : 'none'"
        stroke="currentColor"
        stroke-width="1.8"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
        focusable="false"
    >
        <path
            d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78Z"
        />
    </svg>
</template>

<style scoped>
.heart-icon {
    flex-shrink: 0;
    vertical-align: -0.18em;
}
.heart-icon-active {
    color: #dc2626;
}
</style>
