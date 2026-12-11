<script setup>
import { ref, computed } from 'vue';
import { usePreview } from '../previewStore.js';
import PageHead from '../components/PageHead.vue';
const p = usePreview(),
    onlySaved = ref(false),
    compare = ref([]),
    comparing = ref(false),
    results = computed(() => p.data.results.filter((x) => !onlySaved.value || x.saved)),
    selected = computed(() => p.data.results.filter((x) => compare.value.includes(x.id)));
function toggle(id) {
    if (compare.value.includes(id)) compare.value = compare.value.filter((x) => x !== id);
    else if (compare.value.length < 3) compare.value.push(id);
}
</script>
<template>
    <PageHead
        eyebrow="PERSONAL WARDROBE"
        title="My outfits."
        subtitle="후속 MVP · 현재 세션에서만 보관되는 샘플 코디"
    />
    <div class="button-row">
        <button
            class="btn"
            @click="
                onlySaved = !onlySaved;
                comparing = false;
            "
        >
            {{ onlySaved ? '전체 결과' : '저장한 코디만' }}</button><button
            class="btn btn-primary"
            :disabled="selected.length < 2"
            @click="comparing = !comparing"
        >
            {{ comparing ? '목록으로' : '선택 비교 (' + selected.length + ')' }}</button
        ><RouterLink class="btn" to="/fitting">새 피팅</RouterLink>
    </div>
    <div class="aa-outfit-grid section" v-if="!comparing">
        <article class="aa-outfit-card" v-for="r in results" :key="r.id">
            <RouterLink class="aa-outfit-image" :to="'/fitting/results/' + r.id"
                ><img :src="r.imageUrl" alt="샘플 모델" /><span>MOCK SAMPLE</span></RouterLink
            >
            <div class="aa-outfit-info">
                <h3>{{ r.items.map((x) => x.productName).join(' + ') }}</h3>
                <label class="check-row"
                    ><input
                        type="checkbox"
                        :checked="compare.includes(r.id)"
                        @change="toggle(r.id)"
                        :disabled="!compare.includes(r.id) && compare.length >= 3"
                    />비교 선택</label
                >
                <div class="button-row">
                    <button class="btn btn-small" @click="r.saved = !r.saved">
                        {{ r.saved ? '보관 해제' : '보관' }}</button><button
                        class="btn btn-small"
                        @click="p.removeResult(r.id)"
                    >
                        삭제
                    </button>
                </div>
            </div>
        </article>
    </div>
    <div v-else class="aa-compare-grid section">
        <article v-for="r in selected" :key="r.id" class="aa-compare-card">
            <div class="aa-compare-image">
                <img :src="r.imageUrl" alt="샘플" /><span>MOCK SAMPLE</span>
            </div>
            <div class="aa-compare-copy">
                <h3>{{ r.items.map((x) => x.productName).join(' + ') }}</h3>
                <p>{{ r.report }}</p>
            </div>
        </article>
    </div>
    <div v-if="!results.length" class="empty-state">피팅 결과가 없습니다.</div>
</template>
