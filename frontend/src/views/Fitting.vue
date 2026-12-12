<script setup>
import { computed, ref, watch, onUnmounted } from 'vue';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
import ProductCard from '../components/ProductCard.vue';
import { usePreview } from '../previewStore.js';
import { useRouter } from 'vue-router';
import { isMock } from '../api/index.js';
import { selectItem } from '../api/preview-domain.js';
const preview = usePreview(),
    router = useRouter(),
    busy = ref(false),
    error = ref(''),
    scenario = ref('success'),
    pane = ref('photo'),
    search = ref('');
async function run() {
    if (!isMock || !chosen.value.length || !s.photo?.imageUrl || busy.value) return;
    if (chosen.value.some((x) => !x.stockQuantity)) {
        error.value = '선택한 상품의 재고를 확인해 주세요.';
        return;
    }
    busy.value = true;
    error.value = '';
    const memberId = s.member.memberId;
    try {
        const response = await fetch(s.photo.imageUrl);
        if (!response.ok) throw Error('원본 사진을 읽지 못했습니다.');
        const blob = await response.blob();
        if (s.member?.memberId !== memberId || router.currentRoute.value.path !== '/fitting')
            return;
        const d = preview.ensure();
        if (d.pending?.originalUrl?.startsWith('blob:')) URL.revokeObjectURL(d.pending.originalUrl);
        d.pending = {
            items: JSON.parse(JSON.stringify(chosen.value)),
            originalUrl: URL.createObjectURL(blob),
            scenario: scenario.value,
        };
        router.push('/fitting-processing');
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
    }
}
const s = useShop(),
    selected = ref([]),
    category = ref('');
const items = computed(() =>
    s.wishlist.filter(
        (p) =>
            p.status === 'ON_SALE' &&
            (!category.value || p.categoryId === Number(category.value)) &&
            p.productName.includes(search.value),
    ),
);
const chosen = computed(() =>
    s.wishlist.filter((p) => selected.value.includes(p.productId) && p.status === 'ON_SALE'),
);
watch(
    () => s.wishlist,
    () => {
        selected.value = selected.value.filter((id) =>
            s.wishlist.some((p) => p.productId === id && p.status === 'ON_SALE'),
        );
    },
);
function select(p) {
    selected.value = selectItem(chosen.value, p).map((x) => x.productId);
}
</script>
<template>
    <PageHead
        eyebrow="YOUR PERSONAL STUDIO"
        title="Fitting room."
        subtitle="마음에 담은 옷으로 완성하는 나만의 코디."
    />
    <div class="fitting-mobile-tabs">
        <button
            v-for="[key, label] in [
                ['items', '찜 상품'],
                ['photo', '내 사진'],
                ['outfit', '코디 구성'],
            ]"
            :key="key"
            class="tab"
            :class="{ active: pane === key }"
            @click="pane = key"
        >
            {{ label }}
        </button>
    </div>
    <div class="fitting-layout" :data-pane="pane">
        <section class="fitting-panel" data-fit-pane="items">
            <h2>01. 찜 상품</h2>
            <p class="help">같은 카테고리에서 한 상품씩 선택 (임시 UI 규칙)</p>
            <div class="tabs">
                <button class="tab" :class="{ active: !category }" @click="category = ''">
                    전체</button
                ><button
                    v-for="c in s.categories"
                    :key="c.categoryId"
                    class="tab"
                    :class="{ active: category === c.categoryId }"
                    @click="category = c.categoryId"
                >
                    {{ c.categoryName }}
                </button>
            </div>
            <input class="input" v-model="search" placeholder="찜 상품 검색" />
            <div class="mini-product-grid fitting-items">
                <ProductCard v-for="p in items" :key="p.productId" :product="p"
                    ><button
                        class="btn btn-small btn-wide"
                        :class="{ 'btn-primary': selected.includes(p.productId) }"
                        @click="select(p)"
                        :disabled="!p.stockQuantity"
                    >
                        {{ selected.includes(p.productId) ? '선택 해제' : '선택' }}
                    </button></ProductCard
                >
            </div>
            <div v-if="!items.length" class="empty-state">
                <RouterLink class="btn" to="/products">상품 탐색</RouterLink>
            </div>
        </section>
        <section class="fitting-photo-column" data-fit-pane="photo">
            <div class="fitting-preview">
                <span class="preview-label">ORIGINAL PHOTO</span
                ><img v-if="s.photo?.imageUrl" :src="s.photo.imageUrl" alt="원본 사진" /><span
                    v-else
                    class="muted"
                    >전신사진을 등록해 주세요.</span
                >
            </div>
            <div class="fitting-meta">
                <span>내 전신사진</span><RouterLink to="/photo">등록 / 변경 →</RouterLink>
            </div>
        </section>
        <section class="fitting-panel fitting-details" data-fit-pane="outfit">
            <div>
                <h2>02. 선택한 아이템</h2>
                <div v-for="p in chosen" :key="p.productId" class="selected-product">
                    <img :src="p.imageUrl" :alt="p.productName" /><strong>{{
                        p.productName
                    }}</strong
                    ><button class="icon-btn" @click="select(p)">×</button>
                </div>
                <p v-if="!chosen.length" class="help">왼쪽에서 상품을 선택하세요.</p>
                <div class="fitting-advice">
                    <h3>내 체형 프로필</h3>
                    <p>
                        {{ s.profile?.fittingBodyType || s.profile?.bodyType || '분석 결과 없음' }}
                    </p>
                    <RouterLink to="/profile">프로필 확인 →</RouterLink>
                </div>
                <p class="notice">
                    {{
                        isMock
                            ? '개발용 샘플 이미지로 전체 피팅 흐름을 확인합니다. 실제 합성은 아닙니다.'
                            : 'AI 서버 연동 규격 확정 후 활성화됩니다.'
                    }}
                </p>
                <label v-if="isMock" class="field"
                    >테스트 상태<select v-model="scenario">
                        <option value="success">성공</option>
                        <option value="failure">실패</option>
                        <option value="timeout">시간 초과</option>
                        <option value="partial">일부 완료</option>
                        <option value="quota">이용 한도</option>
                    </select></label
                >
                <p v-if="error" class="error-text">{{ error }}</p>
                <p v-if="busy" role="status"><span class="spinner"></span> 가상피팅 생성 중…</p>
                <button
                    class="btn btn-primary btn-wide"
                    :disabled="busy || !isMock || !chosen.length || !s.photo?.imageUrl"
                    @click="run"
                >
                    {{ busy ? '생성 중' : 'AI 가상피팅 실행' }}</button><RouterLink
                    v-if="isMock"
                    class="btn btn-wide"
                    to="/fitting/closet"
                    >착장 보관함</RouterLink
                >
            </div>
        </section>
    </div>
</template>
