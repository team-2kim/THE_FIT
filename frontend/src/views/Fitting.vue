<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import PageHead from '../components/PageHead.vue';
import ProductCard from '../components/ProductCard.vue';
import ToastNotice from '../components/ToastNotice.vue';
import { api, isMock } from '../api/index.js';
import { garmentCategoryFor, updateFittingProductSelection } from '../api/fitting-domain.js';
import { getPhotoSample } from '../api/photo-domain.js';
import { usePreview } from '../previewStore.js';
import { useShop } from '../store.js';

const s = useShop();
const preview = usePreview();
const route = useRoute();
const router = useRouter();
const busy = ref(false);
const error = ref('');
const scenario = ref('success');
const pane = ref('photo');
const search = ref('');
const category = ref('');
const selectedIds = ref([]);
const replacementToast = ref('');
const toastKey = ref(0);
const primaryCategories = computed(() => s.categories.filter((c) => !c.parentCategoryId));
const categoryParents = computed(
    () => new Map(s.categories.map((c) => [c.categoryId, c.parentCategoryId])),
);
const selected = computed(() =>
    selectedIds.value.map((id) => s.wishlist.find((p) => p.productId === id)).filter(Boolean),
);
const items = computed(() =>
    s.wishlist.filter(
        (p) =>
            p.status === 'ON_SALE' &&
            (!category.value ||
                (categoryParents.value.get(p.categoryId) ?? p.categoryId) === category.value) &&
            p.productName.includes(search.value),
    ),
);
const personalPhotoSrc = computed(() => (isMock ? s.photo?.imageUrl || '' : s.photoUrl));
const sampleModel = computed(() =>
    getPhotoSample({ profile: s.profile, photo: s.photo, photoUrl: personalPhotoSrc.value }),
);
const photoSrc = computed(() => personalPhotoSrc.value || sampleModel.value?.src || '');
const failedPhotoSrc = ref('');
const hasPhoto = computed(() => Boolean(photoSrc.value) && failedPhotoSrc.value !== photoSrc.value);
watch(photoSrc, () => {
    failedPhotoSrc.value = '';
});
const selectionMessages = {
    TOO_MANY_PRODUCTS: '상품은 최대 4개까지 선택할 수 있습니다.',
    DUPLICATE_CATEGORY: '같은 의류 분류 상품은 하나만 선택할 수 있습니다.',
    DRESS_CONFLICT: '원피스는 상의 또는 하의와 함께 선택할 수 없습니다.',
    UNSUPPORTED_CATEGORY: '가상 피팅을 지원하지 않는 카테고리입니다.',
};

watch(
    () => s.wishlist,
    () => {
        selectedIds.value = selectedIds.value.filter((id) =>
            s.wishlist.some((p) => p.productId === id && p.status === 'ON_SALE'),
        );
    },
    { deep: true },
);

function select(product) {
    error.value = '';
    replacementToast.value = '';
    try {
        const result = updateFittingProductSelection(selected.value, product, s.categories);
        selectedIds.value = result.selected.map((item) => item.productId);
        if (result.replacedProduct) {
            const categoryName =
                {
                    TOP: '상의',
                    BOTTOM: '하의',
                    OUTER: '아우터',
                    DRESS: '원피스',
                    SHOES: '신발',
                }[garmentCategoryFor(result.replacedProduct, s.categories)] || '상품';
            const particle = categoryName === '신발' ? '을' : '를';
            replacementToast.value = `기존 ${categoryName}${particle} 새로운 상품으로 교체했어요.`;
            toastKey.value++;
        }
    } catch (e) {
        error.value = selectionMessages[e.message] || e.message;
    }
}

onMounted(() => {
    const productId = Number(route.query.productId);
    if (productId && s.wishlist.some((item) => item.productId === productId))
        selectedIds.value = [productId];
});

async function run() {
    if (busy.value || !selected.value.length) return;
    if (!hasPhoto.value) {
        error.value = '가상 피팅을 시작하려면 전신사진을 등록하거나 체형 분석을 완료해 주세요.';
        return;
    }
    if (selected.value.some((item) => !item.stockQuantity || item.status !== 'ON_SALE')) {
        error.value = '선택한 상품의 판매 상태와 재고를 확인해 주세요.';
        return;
    }
    busy.value = true;
    error.value = '';
    try {
        if (isMock) {
            const response = await fetch(photoSrc.value);
            if (!response.ok) throw new Error('원본 사진을 읽지 못했습니다.');
            const blob = await response.blob();
            const data = preview.ensure();
            if (data.pending?.originalUrl?.startsWith('blob:'))
                URL.revokeObjectURL(data.pending.originalUrl);
            data.pending = {
                items: JSON.parse(JSON.stringify(selected.value)),
                originalUrl: URL.createObjectURL(blob),
                scenario: scenario.value,
            };
            await router.push('/fitting-processing');
            return;
        }
        const accepted = await api.createVirtualFitting(selectedIds.value);
        sessionStorage.setItem(
            `the-fit-virtual-fitting:${s.member.memberId}`,
            JSON.stringify({ fittingId: accepted.fittingId, startedAt: Date.now() }),
        );
        await router.push({
            path: '/fitting-processing',
            query: { fittingId: accepted.fittingId },
        });
    } catch (e) {
        if (e.status === 401) {
            s.clear();
            await router.replace({ path: '/login', query: { next: '/fitting' } });
            return;
        }
        const messages = {
            VIRTUAL_FITTING_QUEUE_FULL: '요청이 잠시 몰리고 있습니다. 잠시 후 다시 시도해 주세요.',
            INVALID_PRODUCT_COMBINATION: '선택한 상품 조합을 다시 확인해 주세요.',
            NO_ACTIVE_MEMBER_IMAGE: '활성 전신사진을 등록한 뒤 다시 시도해 주세요.',
            MEMBER_IMAGE_NOT_FOUND: '전신사진을 등록하거나 체형 분석을 완료해 주세요.',
            SAMPLE_MODEL_NOT_FOUND: '체형 샘플 모델 이미지를 찾을 수 없습니다.',
            PRODUCT_NOT_ON_SALE: '판매가 종료된 상품이 포함되어 있습니다.',
            PRODUCT_OUT_OF_STOCK: '품절된 상품은 가상 피팅에 사용할 수 없습니다.',
        };
        error.value = messages[e.code] || e.message || '가상 피팅 요청을 접수하지 못했습니다.';
    } finally {
        busy.value = false;
    }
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
            <p class="help">상의·하의·아우터·원피스·신발에서 최대 4개까지 선택할 수 있어요.</p>
            <div class="tabs">
                <button class="tab" :class="{ active: !category }" @click="category = ''">
                    전체
                </button>
                <button
                    v-for="c in primaryCategories"
                    :key="c.categoryId"
                    class="tab"
                    :class="{ active: category === c.categoryId }"
                    @click="category = c.categoryId"
                >
                    {{ c.categoryName }}
                </button>
            </div>
            <input v-model="search" class="input" placeholder="찜 상품 검색" />
            <div class="mini-product-grid fitting-items">
                <ProductCard v-for="p in items" :key="p.productId" :product="p">
                    <button
                        class="btn btn-small btn-wide"
                        :class="{ 'btn-primary': selectedIds.includes(p.productId) }"
                        :disabled="!p.stockQuantity || p.status !== 'ON_SALE'"
                        @click="select(p)"
                    >
                        {{ selectedIds.includes(p.productId) ? '선택 해제' : '선택' }}
                    </button>
                </ProductCard>
            </div>
            <div v-if="!items.length" class="empty-state">
                <RouterLink class="btn" to="/products">상품 탐색</RouterLink>
            </div>
        </section>
        <section class="fitting-photo-column" data-fit-pane="photo">
            <div class="fitting-preview">
                <span class="preview-label">{{
                    sampleModel ? 'SAMPLE MODEL' : 'ORIGINAL PHOTO'
                }}</span>
                <img
                    v-if="hasPhoto"
                    :key="photoSrc"
                    :src="photoSrc"
                    :alt="sampleModel ? `${sampleModel.label} 체형 샘플 모델` : '원본 전신사진'"
                    @error="failedPhotoSrc = photoSrc"
                />
                <span v-else class="muted">{{
                    photoSrc
                        ? '사진을 불러올 수 없습니다.'
                        : '전신사진을 등록하거나 체형 분석을 완료해 주세요.'
                }}</span>
            </div>
            <div class="fitting-meta">
                <span>{{
                    sampleModel ? `${sampleModel.label} 체형 샘플 모델` : '내 전신사진'
                }}</span><RouterLink to="/photo">등록 / 변경 →</RouterLink>
            </div>
        </section>
        <section class="fitting-panel fitting-details" data-fit-pane="outfit">
            <div>
                <h2>02. 선택한 아이템 ({{ selected.length }}/4)</h2>
                <div v-for="p in selected" :key="p.productId" class="selected-product">
                    <img :src="p.imageUrl" :alt="p.productName" /><strong>{{
                        p.productName
                    }}</strong
                    ><button class="icon-btn" @click="select(p)">×</button>
                </div>
                <p v-if="!selected.length" class="help">왼쪽에서 상품을 선택하세요.</p>
                <div class="fitting-advice">
                    <h3>내 체형 프로필</h3>
                    <p>
                        {{ s.profile?.fittingBodyType || s.profile?.bodyType || '분석 결과 없음' }}
                    </p>
                    <RouterLink to="/profile">프로필 확인 →</RouterLink>
                </div>
                <label v-if="isMock" class="field"
                    >테스트 상태<select v-model="scenario">
                        <option value="success">성공</option>
                        <option value="failure">실패</option>
                        <option value="timeout">시간 초과</option>
                        <option value="partial">일부 완료</option>
                        <option value="quota">이용 한도</option>
                    </select></label
                >
                <p v-if="error" class="error-text" role="alert">{{ error }}</p>
                <p v-if="busy" role="status"><span class="spinner"></span> 가상 피팅 요청 중…</p>
                <button
                    class="btn btn-primary btn-wide"
                    :disabled="busy || !selected.length || !hasPhoto"
                    @click="run"
                >
                    {{ busy ? '요청 중' : 'AI 가상 피팅 실행' }}
                </button>
                <RouterLink class="btn btn-wide" to="/fitting/closet">착장 보관함</RouterLink>
            </div>
        </section>
    </div>
    <ToastNotice
        v-if="replacementToast"
        :key="toastKey"
        :message="replacementToast"
        :duration="2500"
    />
</template>
