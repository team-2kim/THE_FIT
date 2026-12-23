<script setup>
import { usePreview } from '../previewStore.js';
const preview = usePreview();
import { ref, computed, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { useShop } from '../store.js';
import { getDefaultFreeOption, isOptionSoldOut, isProductSoldOut } from '../api/domain.js';
import { createCartItemRequest } from '../api/cart-domain.js';
import {
    getProductDetailAttributes,
    normalizeOptionalProductText,
} from '../api/product-detail-domain.js';
import { beginCheckout } from '../api/order-domain.js';
import HeartIcon from '../components/HeartIcon.vue';

const s = useShop(),
    route = useRoute(),
    r = useRouter(),
    p = ref(null),
    loading = ref(true),
    error = ref(''),
    busy = ref(false),
    addingToCart = ref(false),
    selectedProductOptionId = ref(null);
const cartNotice = ref('');
const cartNoticeType = ref('success');
let requestVersion = 0;

const liked = computed(() => s.wishlist.some((x) => x.productId === p.value?.productId));
const productOptions = computed(() => (Array.isArray(p.value?.options) ? p.value.options : []));
const productDescription = computed(() => normalizeOptionalProductText(p.value?.description));
const detailAttributes = computed(() => getProductDetailAttributes(p.value));
const selectedOption = computed(
    () =>
        productOptions.value.find(
            (option) => String(option.productOptionId) === String(selectedProductOptionId.value),
        ) || null,
);
const selectedSize = computed(() => selectedOption.value?.size ?? null);
const selectedStockQuantity = computed(() => {
    const quantity = selectedOption.value?.stockQuantity;
    return quantity !== null &&
        quantity !== undefined &&
        quantity !== '' &&
        Number.isFinite(Number(quantity))
        ? Number(quantity)
        : null;
});
const isSoldOut = computed(
    () =>
        isProductSoldOut(p.value) ||
        (productOptions.value.length > 0 && productOptions.value.every(optionOutOfStock)),
);
const canPurchase = computed(
    () =>
        Boolean(selectedOption.value) &&
        !isSoldOut.value &&
        !isOptionSoldOut(selectedOption.value) &&
        selectedStockQuantity.value !== null &&
        selectedStockQuantity.value > 0,
);
// Later cart requests can use this shape without retaining duplicate option state.
const cartRequest = computed(() =>
    createCartItemRequest(selectedProductOptionId.value, canPurchase.value),
);

function optionUnavailable(option) {
    const quantity = option?.stockQuantity;
    return (
        optionOutOfStock(option) ||
        quantity === null ||
        quantity === undefined ||
        quantity === '' ||
        !Number.isFinite(Number(quantity))
    );
}

function optionOutOfStock(option) {
    const quantity = option?.stockQuantity;
    return (
        isOptionSoldOut(option) ||
        (quantity !== null &&
            quantity !== undefined &&
            quantity !== '' &&
            Number.isFinite(Number(quantity)) &&
            Number(quantity) <= 0)
    );
}

function chooseOption(option) {
    if (isSoldOut.value || optionUnavailable(option)) return;
    selectedProductOptionId.value = option.productOptionId;
}

watch(
    () => route.params.id,
    async (productId) => {
        const version = ++requestVersion;
        p.value = null;
        selectedProductOptionId.value = null;
        loading.value = true;
        error.value = '';
        try {
            const product = await api.product(productId);
            if (version !== requestVersion) return;
            p.value = product;
            const defaultOption = getDefaultFreeOption(
                Array.isArray(product?.options) ? product.options : [],
            );
            if (defaultOption && !isProductSoldOut(product)) {
                selectedProductOptionId.value = defaultOption.productOptionId;
            }
        } catch (e) {
            if (version === requestVersion) error.value = e.message;
        } finally {
            if (version === requestVersion) loading.value = false;
        }
    },
    { immediate: true },
);

async function heart(fit = false) {
    if (!s.member) return r.push({ path: '/login', query: { next: route.fullPath } });
    busy.value = true;
    try {
        if (!fit || !liked.value) await s.heart(p.value.productId);
        if (fit) r.push({ path: '/fitting', query: { productId: p.value.productId } });
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
    }
}

async function addCart() {
    if (!canPurchase.value || !cartRequest.value || addingToCart.value) return;
    if (!s.member) {
        r.push({ path: '/login', query: { next: route.fullPath } });
        return;
    }

    addingToCart.value = true;
    cartNotice.value = '';
    try {
        if (isMock) {
            preview.add({
                ...p.value,
                productOptionId: cartRequest.value.productOptionId,
                selectedSize: selectedSize.value,
                stockQuantity: selectedStockQuantity.value,
            });
            await r.push('/cart');
            return;
        }

        const { cartSynced } = await s.addCartItem(cartRequest.value.productOptionId, 1);
        cartNoticeType.value = cartSynced ? 'success' : 'warning';
        cartNotice.value = cartSynced
            ? '장바구니에 상품을 담았습니다.'
            : '상품을 담았습니다. 장바구니 최신 정보를 불러오지 못했습니다.';
    } catch (e) {
        if (e.status === 401) {
            await r.push({ path: '/login', query: { next: route.fullPath } });
            return;
        }

        const messages = {
            PRODUCT_OPTION_NOT_FOUND:
                '상품 옵션을 찾을 수 없습니다. 상품 정보를 새로고침해 주세요.',
            PRODUCT_NOT_ON_SALE: '판매가 중단된 상품입니다.',
            PRODUCT_OPTION_INACTIVE: '현재 판매하지 않는 옵션입니다.',
            PRODUCT_OUT_OF_STOCK: '선택한 옵션이 품절되었습니다.',
            INSUFFICIENT_STOCK: '요청한 수량보다 현재 옵션 재고가 적습니다.',
        };
        cartNoticeType.value = 'error';
        cartNotice.value = messages[e.code] || e.message || '장바구니에 담지 못했습니다.';

        if (e.status === 409) {
            try {
                const latest = await api.product(p.value.productId);
                if (latest) p.value = latest;
            } catch {
                // The request error above remains the actionable message.
            }
        }
    } finally {
        addingToCart.value = false;
    }
}

function buyNow() {
    if (!canPurchase.value || !selectedProductOptionId.value || addingToCart.value) return;
    if (!s.member) {
        r.push({ path: '/login', query: { next: route.fullPath } });
        return;
    }

    const { draft, resumed } = beginCheckout(s.member.memberId, {
        orderType: 'DIRECT',
        items: [{ productOptionId: Number(selectedProductOptionId.value), quantity: 1 }],
    });
    if (!draft) {
        cartNoticeType.value = 'error';
        cartNotice.value = '선택한 상품을 주문서로 전달하지 못했습니다.';
        return;
    }
    cartNoticeType.value = resumed ? 'warning' : 'success';
    cartNotice.value = resumed
        ? '이전 주문 요청의 결과가 확인되지 않았습니다. 기존 주문서를 이어서 확인합니다.'
        : '';
    void r.push('/checkout');
}
</script>
<template>
    <div v-if="loading" class="loading"><span class="spinner" /></div>
    <div v-else-if="!p" class="empty-state">
        <p>{{ error || '상품이 없거나 판매가 중단되었습니다.' }}</p>
        <RouterLink class="btn" to="/products">상품 목록</RouterLink>
    </div>
    <template v-else
        ><div class="breadcrumb">
            <RouterLink to="/">HOME</RouterLink> / <RouterLink to="/products">SHOP</RouterLink> /
            {{ p.productName }}
        </div>
        <div class="detail-grid">
            <div class="detail-photo"><img :src="p.imageUrl" :alt="p.productName" /></div>
            <section class="detail-info">
                <p class="eyebrow">
                    {{ s.styles.find((x) => x.styleId === p.styleId)?.styleName }}
                </p>
                <h1>{{ p.productName }}</h1>
                <p class="detail-price">{{ p.price.toLocaleString() }}원</p>
                <p v-if="productDescription" class="detail-description">
                    {{ productDescription }}
                </p>
                <dl v-if="detailAttributes.length" class="attribute-list">
                    <div v-for="attribute in detailAttributes" :key="attribute.key">
                        <dt>{{ attribute.label }}</dt>
                        <dd>{{ attribute.value }}</dd>
                    </div>
                </dl>

                <section
                    v-if="productOptions.length"
                    class="size-selection"
                    aria-labelledby="product-size-label"
                >
                    <h2 id="product-size-label" class="size-selection-title">SIZE</h2>
                    <div class="size-option-list" role="group" aria-labelledby="product-size-label">
                        <button
                            v-for="option in productOptions"
                            :key="option.productOptionId"
                            type="button"
                            class="size-option"
                            :class="{
                                'is-selected':
                                    String(selectedProductOptionId) ===
                                    String(option.productOptionId),
                                'is-sold-out': optionOutOfStock(option),
                                'is-unavailable':
                                    optionUnavailable(option) && !optionOutOfStock(option),
                            }"
                            :disabled="isSoldOut || optionUnavailable(option)"
                            :aria-pressed="
                                String(selectedProductOptionId) === String(option.productOptionId)
                            "
                            :aria-label="`사이즈 ${option.size}${
                                optionOutOfStock(option)
                                    ? ', 품절'
                                    : optionUnavailable(option)
                                      ? ', 재고 정보 없음'
                                      : ''
                            }`"
                            @click="chooseOption(option)"
                        >
                            <span class="size-option-label">{{ option.size }}</span>
                            <span v-if="optionOutOfStock(option)" class="size-option-status">
                                품절
                            </span>
                            <span v-else-if="optionUnavailable(option)" class="size-option-status">
                                재고 확인 중
                            </span>
                        </button>
                    </div>
                </section>

                <p v-if="isSoldOut" class="notice warning option-notice" role="status">
                    현재 품절된 상품입니다.
                </p>
                <p
                    v-else-if="productOptions.length === 0"
                    class="notice warning option-notice"
                    role="status"
                >
                    옵션 정보가 없어 구매할 수 없습니다.
                </p>
                <p
                    v-else-if="productOptions.every(optionUnavailable)"
                    class="notice warning option-notice"
                    role="status"
                >
                    옵션 재고 정보를 확인할 수 없어 구매할 수 없습니다.
                </p>
                <p v-else class="option-stock" aria-live="polite">
                    <template v-if="!selectedOption">사이즈를 선택해 주세요.</template>
                    <template v-else-if="selectedStockQuantity === null">
                        선택한 옵션의 재고 정보를 확인할 수 없습니다.
                    </template>
                    <template v-else-if="selectedStockQuantity <= 5">
                        재고 {{ selectedStockQuantity }}개 남음
                    </template>
                    <template v-else>재고 있음</template>
                </p>

                <div class="button-row">
                    <button
                        class="btn"
                        :disabled="busy || addingToCart || !canPurchase"
                        @click="addCart"
                    >
                        {{ addingToCart ? '담는 중...' : '장바구니 담기' }}</button><button
                        v-if="!isMock"
                        class="btn btn-primary"
                        :disabled="busy || addingToCart || !canPurchase"
                        @click="buyNow"
                    >
                        바로 구매</button
                    ><button class="btn" :aria-pressed="liked" :disabled="busy" @click="heart()">
                        <HeartIcon :active="liked" />{{ liked ? '찜 해제' : '찜하기' }}</button
                    ><button class="btn btn-primary" :disabled="busy" @click="heart(true)">
                        피팅룸에서 보기
                    </button>
                </div>
                <p class="error-text" v-if="error">{{ error }}</p>
                <div
                    v-if="cartNotice"
                    class="cart-add-feedback"
                    :class="`notice ${cartNoticeType}`"
                >
                    <p role="status" aria-live="polite">{{ cartNotice }}</p>
                    <div v-if="cartNoticeType !== 'error' && !isMock" class="button-row">
                        <button class="text-button" type="button" @click="cartNotice = ''">
                            계속 쇼핑하기
                        </button>
                        <RouterLink class="btn btn-small" to="/cart">장바구니 보기</RouterLink>
                    </div>
                </div>
            </section>
        </div></template
    >
</template>
