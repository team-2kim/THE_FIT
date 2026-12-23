<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { usePreview } from '../previewStore.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
import OutfitCartModal from '../components/OutfitCartModal.vue';
import StylingReportModal from '../components/StylingReportModal.vue';
defineProps({ embedded: { type: Boolean, default: false } });
const p = usePreview();
const shop = useShop();
const route = useRoute();
const router = useRouter();
const onlySaved = ref(false);
const compare = ref([]);
const comparing = ref(false);
const results = computed(() => p.data.results.filter((x) => !onlySaved.value || x.saved));
const selected = computed(() => p.data.results.filter((x) => compare.value.includes(x.id)));
const archiveItems = ref([]);
const page = ref(1);
const size = 12;
const totalElements = ref(0);
const totalPages = ref(0);
const loading = ref(false);
const error = ref('');
const busyIds = ref(new Set());
const imageErrors = ref(new Set());
const imageRetries = ref({});
const imageVersions = ref({});
const deleteTarget = ref(null);
const outfitCartTarget = ref(null);
const reportTarget = ref(null);
const deleting = ref(false);
let controller;

function toggle(id) {
    if (compare.value.includes(id)) compare.value = compare.value.filter((x) => x !== id);
    else if (compare.value.length < 3) compare.value.push(id);
}

function setBusy(id, busy) {
    const next = new Set(busyIds.value);
    if (busy) next.add(id);
    else next.delete(id);
    busyIds.value = next;
}

async function handleUnauthorized(apiError) {
    if (apiError.status !== 401) return false;
    shop.clear();
    await router.replace({ path: '/login', query: { next: route.fullPath } });
    return true;
}

function messageFor(apiError) {
    const messages = {
        VIRTUAL_FITTING_DELETE_IN_PROGRESS: '처리 중인 피팅은 삭제할 수 없습니다.',
        STYLING_REPORT_IN_PROGRESS: '리포트 처리가 끝난 뒤 삭제할 수 있습니다.',
    };
    return messages[apiError.code] || apiError.message || '보관함을 불러오지 못했습니다.';
}

async function loadSavedPage(targetPage = page.value) {
    if (isMock || shop.member?.memberId == null) return;
    if (targetPage !== page.value) {
        imageErrors.value = new Set();
        imageRetries.value = {};
    }
    controller?.abort();
    controller = new AbortController();
    const activeController = controller;
    loading.value = true;
    error.value = '';
    try {
        const result = await api.getSavedVirtualFittings({
            page: targetPage,
            size,
            signal: activeController.signal,
        });
        if (activeController.signal.aborted) return;
        archiveItems.value = result.items || [];
        page.value = result.page;
        totalElements.value = result.totalElements || 0;
        totalPages.value = result.totalPages || 0;
    } catch (apiError) {
        if (apiError.name === 'AbortError') return;
        if (apiError.status === 401) await handleUnauthorized(apiError);
        else error.value = messageFor(apiError);
    } finally {
        if (controller === activeController && !activeController.signal.aborted)
            loading.value = false;
    }
}

function pageBy(offset) {
    const target = page.value + offset;
    if (target >= 1 && target <= totalPages.value) loadSavedPage(target);
}

async function toggleSaved(item) {
    if (busyIds.value.has(item.fittingId)) return;
    setBusy(item.fittingId, true);
    try {
        if (item.isSaved) await api.unsaveVirtualFitting(item.fittingId);
        else await api.saveVirtualFitting(item.fittingId);
        const targetPage =
            item.isSaved && archiveItems.value.length === 1 && page.value > 1
                ? page.value - 1
                : page.value;
        await loadSavedPage(targetPage);
    } catch (apiError) {
        if (!(await handleUnauthorized(apiError))) error.value = messageFor(apiError);
    } finally {
        setBusy(item.fittingId, false);
    }
}

async function deleteFitting() {
    if (!deleteTarget.value || deleting.value) return;
    deleting.value = true;
    const fittingId = deleteTarget.value.fittingId;
    try {
        await api.deleteVirtualFitting(fittingId);
        deleteTarget.value = null;
        outfitCartTarget.value = null;
        const targetPage =
            archiveItems.value.length === 1 && page.value > 1 ? page.value - 1 : page.value;
        await loadSavedPage(targetPage);
    } catch (apiError) {
        if (!(await handleUnauthorized(apiError))) error.value = messageFor(apiError);
    } finally {
        deleting.value = false;
    }
}

async function refreshExpiredImage(fittingId) {
    if (imageRetries.value[fittingId]) {
        imageErrors.value = new Set([...imageErrors.value, fittingId]);
        return;
    }
    imageRetries.value = { ...imageRetries.value, [fittingId]: true };
    imageVersions.value = {
        ...imageVersions.value,
        [fittingId]: (imageVersions.value[fittingId] || 0) + 1,
    };
    await loadSavedPage(page.value);
    if (String(reportTarget.value?.fittingId) === String(fittingId)) {
        reportTarget.value = archiveItems.value.find(
            (item) => String(item.fittingId) === String(fittingId),
        );
    }
}

function retryImage(fittingId) {
    const next = new Set(imageErrors.value);
    next.delete(fittingId);
    imageErrors.value = next;
    imageRetries.value = { ...imageRetries.value, [fittingId]: false };
    imageVersions.value = {
        ...imageVersions.value,
        [fittingId]: (imageVersions.value[fittingId] || 0) + 1,
    };
    loadSavedPage(page.value);
}

function formatDate(value) {
    return value ? new Date(value).toLocaleString('ko-KR') : '정보 없음';
}

function viewCart() {
    outfitCartTarget.value = null;
    if (shop.member) void shop.loadCart().catch(() => {});
    void router.push('/cart');
}

function openReport(item) {
    outfitCartTarget.value = null;
    reportTarget.value = item;
}

function openOutfitCart(item) {
    reportTarget.value = null;
    outfitCartTarget.value = item;
}

onMounted(() => {
    if (!isMock) loadSavedPage(1);
});
watch(
    () => shop.member?.memberId,
    (memberId, previousId) => {
        if (previousId === undefined || memberId === previousId) return;
        controller?.abort();
        archiveItems.value = [];
        imageErrors.value = new Set();
        imageRetries.value = {};
        imageVersions.value = {};
        busyIds.value = new Set();
        deleteTarget.value = null;
        reportTarget.value = null;
        outfitCartTarget.value = null;
        error.value = '';
        totalElements.value = 0;
        totalPages.value = 0;
        page.value = 1;
        if (memberId != null) loadSavedPage(1);
    },
);
onUnmounted(() => controller?.abort());
</script>
<template>
    <template v-if="isMock">
        <PageHead
            v-if="!embedded"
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
        <div v-if="!results.length" class="empty-state">
            <h2>아직 저장한 착장이 없어요.</h2>
            <p>가상피팅으로 나만의 스타일을 완성해 보세요.</p>
            <RouterLink class="btn btn-primary" to="/fitting">피팅룸으로 이동</RouterLink>
        </div>
    </template>
    <template v-else>
        <PageHead
            v-if="!embedded"
            eyebrow="PERSONAL WARDROBE"
            title="My outfits."
            subtitle="저장한 가상 피팅 결과와 스타일링 리포트를 확인하세요."
        />
        <div class="aa-archive-toolbar">
            <p>{{ totalElements }}개의 저장 코디</p>
            <RouterLink class="btn" to="/fitting">새 피팅</RouterLink>
        </div>
        <div v-if="loading && !archiveItems.length" class="loading" role="status">
            <span class="spinner" />
            <p>보관함을 불러오는 중입니다.</p>
        </div>
        <div v-else-if="error && !archiveItems.length" class="empty-state">
            <p role="alert">{{ error }}</p>
            <button class="btn" @click="loadSavedPage(page)">다시 불러오기</button>
        </div>
        <div v-else-if="!archiveItems.length" class="empty-state">
            <h2>아직 저장한 착장이 없어요.</h2>
            <p>가상피팅으로 나만의 스타일을 완성해 보세요.</p>
            <RouterLink class="btn btn-primary" to="/fitting">피팅룸으로 이동</RouterLink>
        </div>
        <template v-else>
            <p v-if="error" class="notice error" role="alert">{{ error }}</p>
            <div v-if="loading" class="archive-refresh" role="status">
                목록을 갱신하고 있습니다.
            </div>
            <div class="aa-outfit-grid section">
                <article class="aa-outfit-card" v-for="item in archiveItems" :key="item.fittingId">
                    <div class="aa-outfit-image">
                        <RouterLink
                            v-if="!imageErrors.has(item.fittingId)"
                            :to="`/fitting/results/${item.fittingId}`"
                        >
                            <img
                                :key="`${item.fittingId}:${imageVersions[item.fittingId] || 0}`"
                                :src="item.resultImageUrl"
                                alt="가상 피팅 결과"
                                @error="refreshExpiredImage(item.fittingId)"
                            />
                            <span>AI VIRTUAL FIT · {{ item.modelVersion || 'MODEL' }}</span>
                        </RouterLink>
                        <div v-else class="aa-archive-image-error">
                            <span>결과 이미지를 불러오지 못했습니다.</span>
                            <button class="text-button" @click="retryImage(item.fittingId)">
                                이미지 주소 갱신
                            </button>
                        </div>
                    </div>
                    <div class="aa-outfit-info">
                        <h3>
                            <RouterLink :to="`/fitting/results/${item.fittingId}`">
                                {{
                                    (item.products || [])
                                        .map((product) => product.productName)
                                        .join(' + ') || '저장된 코디'
                                }}
                            </RouterLink>
                        </h3>
                        <p class="small">저장 {{ formatDate(item.savedAt) }}</p>
                        <div class="aa-archive-products">
                            <div
                                v-for="product in item.products"
                                :key="product.productId"
                                class="aa-archive-product"
                            >
                                <img :src="product.imageUrl" :alt="product.productName" />
                                <span>
                                    <strong>{{ product.productName }}</strong>
                                    <small
                                        >{{ Number(product.price).toLocaleString() }}원 ·
                                        {{ product.garmentCategory }}</small
                                    >
                                </span>
                            </div>
                        </div>
                        <div class="button-row">
                            <button
                                class="btn btn-small btn-primary"
                                type="button"
                                :disabled="busyIds.has(item.fittingId)"
                                @click="openOutfitCart(item)"
                            >
                                착장 장바구니 담기
                            </button>
                            <button
                                class="btn btn-small aa-archive-report-button"
                                type="button"
                                @click="openReport(item)"
                            >
                                AI 스타일링 리포트
                            </button>
                            <RouterLink
                                class="btn btn-small"
                                :to="`/fitting/results/${item.fittingId}`"
                            >
                                결과 상세
                            </RouterLink>
                            <button
                                class="btn btn-small"
                                :disabled="busyIds.has(item.fittingId)"
                                @click="toggleSaved(item)"
                            >
                                {{ busyIds.has(item.fittingId) ? '처리 중…' : '보관 해제' }}
                            </button>
                            <button
                                class="btn btn-small"
                                :disabled="busyIds.has(item.fittingId)"
                                @click="deleteTarget = item"
                            >
                                결과 삭제
                            </button>
                        </div>
                    </div>
                </article>
            </div>
            <nav v-if="totalPages > 1" class="aa-archive-pagination" aria-label="보관함 페이지">
                <button class="btn" :disabled="page <= 1 || loading" @click="pageBy(-1)">
                    이전
                </button>
                <span>{{ page }} / {{ totalPages }}</span>
                <button class="btn" :disabled="page >= totalPages || loading" @click="pageBy(1)">
                    다음
                </button>
            </nav>
        </template>
        <div v-if="deleteTarget" class="aa-confirm-backdrop" @click.self="deleteTarget = null">
            <section
                class="aa-confirm-dialog"
                role="dialog"
                aria-modal="true"
                aria-labelledby="archive-delete-title"
            >
                <p class="eyebrow">DELETE FITTING</p>
                <h2 id="archive-delete-title">피팅 결과를 삭제할까요?</h2>
                <p>
                    보관 해제는 이 목록에서만 제거합니다. 결과 삭제는 피팅 기록과 연결된 스타일링
                    리포트 조회도 막습니다.
                </p>
                <div class="button-row">
                    <button class="btn" :disabled="deleting" @click="deleteTarget = null">
                        취소
                    </button>
                    <button class="btn btn-primary" :disabled="deleting" @click="deleteFitting">
                        {{ deleting ? '삭제 중…' : '피팅 결과 삭제' }}
                    </button>
                </div>
            </section>
        </div>
        <OutfitCartModal
            :open="Boolean(outfitCartTarget)"
            :products="outfitCartTarget?.products || []"
            :outfit-key="outfitCartTarget?.fittingId || ''"
            @close="outfitCartTarget = null"
            @view-cart="viewCart"
        />
        <StylingReportModal
            :open="Boolean(reportTarget)"
            :fitting-id="reportTarget?.fittingId"
            :member-id="shop.member?.memberId"
            :image-url="reportTarget?.resultImageUrl || ''"
            :products="reportTarget?.products || []"
            :mock="false"
            @close="reportTarget = null"
            @unauthorized="handleUnauthorized"
            @image-error="refreshExpiredImage(reportTarget?.fittingId)"
        />
    </template>
</template>
