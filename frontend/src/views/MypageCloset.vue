<script setup>
import AccountLayout from '../components/AccountLayout.vue';
import PageHead from '../components/PageHead.vue';
import Closet from './Closet.vue';
</script>

<template>
    <PageHead
        eyebrow="PERSONAL WARDROBE"
        title="착장 보관함"
        subtitle="저장한 가상 피팅 결과와 스타일링 리포트를 확인하세요."
    />
    <AccountLayout>
        <Closet embedded />
    </AccountLayout>
</template>
