<script setup>
import { computed, nextTick, onUnmounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import {
    buildOutfitCartBatch,
    canSubmitOutfitCart,
    getAutoSelectedOutfitOption,
    isOutfitOptionPurchasable,
    isPurchasableOutfitProduct,
    selectedOutfitTotal,
    uniqueOutfitProducts,
} from '../api/outfit-cart-domain.js';
import { useShop } from '../store.js';

const props = defineProps({
    open: { type: Boolean, default: false },
    products: { type: Array, default: () => [] },
    outfitKey: { type: [String, Number], default: '' },
});
const emit = defineEmits(['close', 'view-cart']);

const shop = useShop();
const route = useRoute();
const router = useRouter();
const dialog = ref(null);
const items = ref([]);
const submitting = ref(false);
const submittedCount = ref(0);
const submitMessage = ref('');
const submitWarning = ref('');
const submissionUnknown = ref(false);
const focusReturnTarget = ref(null);
let requestVersion = 0;

const selectedProductIds = computed(() =>
    items.value.filter((item) => item.selected).map((item) => item.productId),
);
const selectedOptionIds = computed(() =>
    Object.fromEntries(items.value.map((item) => [String(item.productId), item.selectedOptionId])),
);
const selectedCount = computed(() => selectedProductIds.value.length);
const selectedTotal = computed(() => selectedOutfitTotal(selectedProductIds.value, products.value));
const unselectedSizeCount = computed(
    () =>
        items.value.filter((item) => {
            if (
                !item.selected ||
                item.status !== 'ready' ||
                !isPurchasableOutfitProduct(item.product)
            )
                return false;
            return !isOutfitOptionPurchasable(optionFor(item));
        }).length,
);
const products = computed(() =>
    items.value
        .filter((item) => item.status === 'ready' && item.product)
        .map((item) => item.product),
);
const canSubmit = computed(() =>
    canSubmitOutfitCart(selectedProductIds.value, selectedOptionIds.value, products.value, {
        submitting: submitting.value,
        submissionUnknown: submissionUnknown.value,
        isMock,
    }),
);
const allSelectableSelected = computed(() => {
    const selectable = items.value.filter((item) => item.status === 'ready' && item.available);
    return selectable.length > 0 && selectable.every((item) => item.selected);
});
const someSelectableSelected = computed(
    () =>
        items.value.some((item) => item.status === 'ready' && item.available && item.selected) &&
        !allSelectableSelected.value,
);

function optionFor(item) {
    return (
        item.product?.options?.find(
            (option) => String(option.productOptionId) === String(item.selectedOptionId),
        ) || null
    );
}

function formatPrice(value) {
    const amount = Number(value);
    return Number.isFinite(amount) ? `${amount.toLocaleString('ko-KR')}원` : '가격 정보 없음';
}

function itemMessage(item) {
    if (item.status === 'loading') return '현재 상품 옵션을 확인하고 있습니다.';
    if (item.status === 'error') return item.error;
    if (item.product?.status !== 'ON_SALE') return '판매가 중단된 상품입니다.';
    if (!item.product?.options?.length) return '구매 가능한 옵션이 없습니다.';
    if (
        item.product?.soldOut ||
        item.product.options.every(
            (option) => option?.soldOut === true || Number(option?.stockQuantity) === 0,
        )
    ) {
        return '품절된 상품입니다.';
    }
    if (!item.product.options.some(isOutfitOptionPurchasable)) {
        return '현재 옵션 재고를 확인할 수 없습니다.';
    }
    return '구매할 사이즈를 선택해 주세요.';
}

function stockMessage(item) {
    const option = optionFor(item);
    if (!option) return item.available ? '사이즈를 선택해 주세요.' : itemMessage(item);
    const stock = Number(option.stockQuantity);
    if (!Number.isFinite(stock)) return '재고 정보를 확인할 수 없습니다.';
    if (stock <= 5) return `재고 ${stock}개 남음`;
    return '재고 있음';
}

function makeItem(source) {
    return {
        productId: source.productId,
        source,
        product: null,
        status: 'loading',
        error: '',
        available: false,
        selected: false,
        selectedOptionId: null,
        imageFailed: false,
    };
}

async function loadItem(item, version = requestVersion, preserveSelection = false) {
    const previousSelection = item.selectedOptionId;
    item.status = 'loading';
    item.error = '';
    item.available = false;
    try {
        const product = await api.product(item.productId);
        if (version !== requestVersion || !props.open) return;
        item.product = product;
        item.status = 'ready';
        item.available = isPurchasableOutfitProduct(product);
        if (preserveSelection) {
            const previous = product.options?.find(
                (option) => String(option.productOptionId) === String(previousSelection),
            );
            item.selectedOptionId = isOutfitOptionPurchasable(previous)
                ? previous.productOptionId
                : null;
            if (!item.available) item.selected = false;
        } else {
            const freeOption = getAutoSelectedOutfitOption(product);
            item.selectedOptionId = freeOption?.productOptionId ?? null;
            item.selected = item.available;
        }
    } catch (error) {
        if (version !== requestVersion || !props.open) return;
        item.product = null;
        item.status = 'error';
        item.available = false;
        item.selected = false;
        item.selectedOptionId = null;
        item.error =
            error.status === 404
                ? '상품을 찾을 수 없거나 판매가 중단되었습니다.'
                : error.message || '상품 정보를 불러오지 못했습니다.';
    }
}

async function openModal() {
    requestVersion++;
    const version = requestVersion;
    focusReturnTarget.value = document.activeElement;
    items.value = uniqueOutfitProducts(props.products).map(makeItem);
    submitMessage.value = '';
    submitWarning.value = '';
    submissionUnknown.value = false;
    submittedCount.value = 0;
    submitting.value = false;
    await nextTick();
    if (!props.open || version !== requestVersion) return;
    if (dialog.value && !dialog.value.open) dialog.value.showModal();
    if (!items.value.length) return;
    await Promise.allSettled(items.value.map((item) => loadItem(item, version)));
}

function closeModal() {
    if (submitting.value) return;
    requestVersion++;
    if (dialog.value?.open) dialog.value.close();
    emit('close');
    nextTick(() => {
        if (focusReturnTarget.value?.isConnected) focusReturnTarget.value.focus();
    });
}

function onDialogClose() {
    if (props.open) emit('close');
    if (focusReturnTarget.value?.isConnected) focusReturnTarget.value.focus();
}

function onCancel(event) {
    event.preventDefault();
    closeModal();
}

function toggleAll(event) {
    const selected = event.target.checked;
    items.value.forEach((item) => {
        if (item.status === 'ready' && item.available) item.selected = selected;
    });
}

function toggleItem(item, event) {
    if (!item.available || item.status !== 'ready') return;
    item.selected = event.target.checked;
}

function chooseOption(item, option) {
    if (!item.available || !isOutfitOptionPurchasable(option)) return;
    item.selectedOptionId = option.productOptionId;
}

async function retryItem(item) {
    if (submitting.value) return;
    await loadItem(item, requestVersion, false);
}

async function refreshOptionsAfterConflict() {
    const version = requestVersion;
    await Promise.allSettled(
        items.value
            .filter((item) => item.selected && item.status === 'ready')
            .map((item) => loadItem(item, version, true)),
    );
}

async function submit() {
    if (!canSubmit.value) return;
    if (!shop.member) {
        closeModal();
        await router.push({ path: '/login', query: { next: route.fullPath } });
        return;
    }
    const batch = buildOutfitCartBatch(
        selectedProductIds.value,
        selectedOptionIds.value,
        products.value,
    );
    if (batch.length !== selectedCount.value) return;
    submitting.value = true;
    submitMessage.value = '';
    submitWarning.value = '';
    submissionUnknown.value = false;
    try {
        const { cartSynced } = await shop.addCartItemsBatch(batch);
        submittedCount.value = batch.length;
        submitMessage.value = `선택한 상품 ${batch.length}개를 장바구니에 담았습니다.`;
        if (!cartSynced) {
            submitWarning.value = '등록은 완료했지만 장바구니 최신 정보를 동기화하지 못했습니다.';
        }
    } catch (error) {
        if (error.status === 401) {
            closeModal();
            await router.push({ path: '/login', query: { next: route.fullPath } });
            return;
        }
        submitMessage.value = error.message || '장바구니에 담지 못했습니다.';
        if (error.status === 0) {
            submissionUnknown.value = true;
            submitWarning.value =
                '서버가 등록을 완료했는지 확인할 수 없습니다. 장바구니를 먼저 확인해 주세요.';
        }
        if (error.status === 409 || error.code === 'PRODUCT_OPTION_NOT_FOUND') {
            await refreshOptionsAfterConflict();
        }
    } finally {
        submitting.value = false;
    }
}

watch(
    () => [props.open, props.outfitKey],
    (value, previous) => {
        const [open] = value;
        const wasOpen = previous?.[0] ?? false;
        const outfitChanged = previous?.[1] !== value[1];
        if (open && (!wasOpen || outfitChanged)) void openModal();
        else if (!open) {
            requestVersion++;
            if (dialog.value?.open) dialog.value.close();
        }
    },
    { immediate: true },
);

onUnmounted(() => {
    requestVersion++;
    if (dialog.value?.open) dialog.value.close();
});
</script>

<template>
    <dialog
        ref="dialog"
        class="outfit-cart-dialog"
        aria-labelledby="outfit-cart-title"
        @cancel="onCancel"
        @close="onDialogClose"
        @click.self="closeModal"
    >
        <header class="outfit-cart-header">
            <div>
                <p class="eyebrow">OUTFIT CART</p>
                <h2 id="outfit-cart-title">이 착장을 장바구니에 담기</h2>
                <p>구매할 상품과 사이즈를 선택해 주세요.</p>
            </div>
            <button
                class="outfit-cart-close"
                type="button"
                aria-label="모달 닫기"
                :disabled="submitting"
                @click="closeModal"
            >
                ×
            </button>
        </header>

        <template v-if="submitMessage && submittedCount">
            <div class="outfit-cart-success" role="status" aria-live="polite">
                <h3>{{ submitMessage }}</h3>
                <p v-if="submitWarning" class="notice warning">{{ submitWarning }}</p>
            </div>
            <footer class="outfit-cart-footer">
                <button class="btn" type="button" @click="closeModal">계속 쇼핑하기</button>
                <button class="btn btn-primary" type="button" @click="emit('view-cart')">
                    장바구니 보기
                </button>
            </footer>
        </template>
        <template v-else>
            <div class="outfit-cart-select-all">
                <label>
                    <input
                        type="checkbox"
                        :checked="allSelectableSelected"
                        :indeterminate="someSelectableSelected"
                        :disabled="
                            !items.some((item) => item.status === 'ready' && item.available) ||
                            submitting
                        "
                        @change="toggleAll"
                    />
                    전체 선택
                </label>
                <span>{{ selectedCount }}개 선택</span>
            </div>
            <div class="outfit-cart-list">
                <article v-for="item in items" :key="item.productId" class="outfit-cart-item">
                    <label class="outfit-cart-check">
                        <input
                            type="checkbox"
                            :checked="item.selected"
                            :disabled="item.status !== 'ready' || !item.available || submitting"
                            :aria-label="`${item.source.productName || '상품'} 선택`"
                            @change="toggleItem(item, $event)"
                        />
                    </label>
                    <div class="outfit-cart-image">
                        <img
                            v-if="
                                !item.imageFailed &&
                                (item.product?.imageUrl || item.source.imageUrl)
                            "
                            :src="item.product?.imageUrl || item.source.imageUrl"
                            :alt="
                                item.product?.productName ||
                                item.source.productName ||
                                '상품 이미지'
                            "
                            @error="item.imageFailed = true"
                        />
                        <span v-else aria-hidden="true">THE FIT</span>
                    </div>
                    <div class="outfit-cart-product">
                        <div class="outfit-cart-product-heading">
                            <div>
                                <h3>
                                    {{
                                        item.product?.productName ||
                                        item.source.productName ||
                                        `상품 ${item.productId}`
                                    }}
                                </h3>
                                <p>
                                    {{
                                        item.product
                                            ? formatPrice(item.product.price)
                                            : '현재 가격 확인 중'
                                    }}
                                </p>
                            </div>
                            <span v-if="item.status === 'loading'" class="tiny" role="status"
                                >확인 중…</span
                            >
                        </div>
                        <template v-if="item.status === 'ready' && item.available">
                            <div
                                class="outfit-cart-sizes"
                                role="group"
                                :aria-label="`${item.product.productName} 사이즈 선택`"
                            >
                                <button
                                    v-for="option in item.product.options"
                                    :key="option.productOptionId"
                                    type="button"
                                    class="size-option"
                                    :class="{
                                        'is-selected':
                                            String(item.selectedOptionId) ===
                                            String(option.productOptionId),
                                        'is-sold-out': !isOutfitOptionPurchasable(option),
                                    }"
                                    :disabled="!isOutfitOptionPurchasable(option) || submitting"
                                    :aria-pressed="
                                        String(item.selectedOptionId) ===
                                        String(option.productOptionId)
                                    "
                                    :aria-label="`사이즈 ${option.size}${option.color && option.color !== 'DEFAULT' ? `, 색상 ${option.color}` : ''}${!isOutfitOptionPurchasable(option) ? ', 품절' : ''}`"
                                    @click="chooseOption(item, option)"
                                >
                                    <span>{{ option.size }}</span>
                                    <small v-if="option.color && option.color !== 'DEFAULT'">{{
                                        option.color
                                    }}</small>
                                    <small
                                        v-if="!isOutfitOptionPurchasable(option)"
                                        class="outfit-cart-sold-out"
                                        >품절</small
                                    >
                                </button>
                            </div>
                            <p class="outfit-cart-stock" aria-live="polite">
                                {{ stockMessage(item) }}
                            </p>
                        </template>
                        <div v-else class="outfit-cart-unavailable" role="status">
                            <p>{{ itemMessage(item) }}</p>
                            <button
                                v-if="item.status === 'error'"
                                class="text-button"
                                type="button"
                                :disabled="submitting"
                                @click="retryItem(item)"
                            >
                                다시 조회
                            </button>
                        </div>
                    </div>
                </article>
                <p v-if="!items.length" class="empty-state">이 착장에 상품 정보가 없습니다.</p>
            </div>
            <p v-if="submitMessage" class="outfit-cart-error" role="alert">{{ submitMessage }}</p>
            <p v-if="submitWarning" class="notice warning">{{ submitWarning }}</p>
            <div v-if="submissionUnknown" class="button-row outfit-cart-unknown-actions">
                <button class="btn btn-primary" type="button" @click="emit('view-cart')">
                    장바구니 확인
                </button>
            </div>
            <footer class="outfit-cart-footer">
                <div class="outfit-cart-total">
                    <span>선택 상품 예상 금액 · {{ selectedCount }}개</span>
                    <strong>{{ formatPrice(selectedTotal) }}</strong>
                </div>
                <p v-if="unselectedSizeCount" class="tiny">
                    사이즈 미선택 {{ unselectedSizeCount }}개 · 사이즈를 모두 선택해야 장바구니에
                    담을 수 있습니다.
                </p>
                <p v-if="selectedCount > 20" class="tiny">
                    한 번에 최대 20개 상품까지 담을 수 있습니다.
                </p>
                <div class="button-row">
                    <button class="btn" type="button" :disabled="submitting" @click="closeModal">
                        취소
                    </button>
                    <button
                        class="btn btn-primary"
                        type="button"
                        :disabled="!canSubmit"
                        @click="submit"
                    >
                        {{ submitting ? '담는 중…' : `${selectedCount}개 장바구니 담기` }}
                    </button>
                </div>
            </footer>
        </template>
    </dialog>
</template>
