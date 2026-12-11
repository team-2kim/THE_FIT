<script setup>
defineProps({ eyebrow: String, title: String, subtitle: String });
</script>
<template>
    <div class="page-head">
        <div>
            <p class="eyebrow">{{ eyebrow }}</p>
            <h1 class="page-title">{{ title }}</h1>
            <p v-if="subtitle" class="subtitle">{{ subtitle }}</p>
        </div>
        <div class="head-actions"><slot /></div>
    </div>
</template>
