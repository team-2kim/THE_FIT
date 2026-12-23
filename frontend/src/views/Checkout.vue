<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import {
    clearCheckoutDraft,
    createOrderPayload,
    createOrderRequestId,
    formatWon,
    normalizeDeliveryRequest,
    orderRequestFingerprint,
    readCheckoutDraft,
    writeCheckoutDraft,
} from '../api/order-domain.js';
import { recoverOrderRequest } from '../order-request-recovery.js';
import AddressFormModal from '../components/AddressFormModal.vue';
import PageHead from '../components/PageHead.vue';
import { useShop } from '../store.js';

const shop = useShop();
const router = useRouter();
const draft = ref(null);
const preview = ref(null);
const addresses = ref([]);
const addressesLoaded = ref(false);
const selectedAddressId = ref(null);
const previewLoading = ref(false);
const addressesLoading = ref(false);
const submitting = ref(false);
const confirmed = ref(false);
const error = ref('');
const addressError = ref('');
const notice = ref('');
const addressPickerOpen = ref(false);
const addressModalOpen = ref(false);
const editingAddress = ref(null);
const deliveryChoice = ref('');
const customDeliveryRequest = ref('');
const retryMatches = ref(false);
const retryCheckBusy = ref(false);
const retryConflict = ref(false);
const recoveryBusy = ref(false);
const recoveryStatus = ref('');
const recoveryError = ref('');
const recoveryMessage = ref('');
const failedImageIds = ref([]);
let previewVersion = 0;
let retryVersion = 0;
let recoveryVersion = 0;
let ownerId = null;

const deliveryRequest = computed(() =>
    normalizeDeliveryRequest(
        deliveryChoice.value === 'custom'
            ? customDeliveryRequest.value
            : deliveryChoice.value || null,
    ),
);
const attempt = computed(() => draft.value?.attempt || null);
const isRetry = computed(() => Boolean(attempt.value));
const selectedAddress = computed(() => {
    const selected = addresses.value.find(
        (address) => String(address.addressId) === String(selectedAddressId.value),
    );
    if (selected) return selected;
    const fallback = preview.value?.defaultAddress;
    return String(fallback?.addressId) === String(selectedAddressId.value) ? fallback : null;
});
const items = computed(() => (Array.isArray(preview.value?.items) ? preview.value.items : []));
const canSubmit = computed(
    () =>
        Boolean(draft.value) &&
        !previewLoading.value &&
        !addressesLoading.value &&
        !submitting.value &&
        !retryCheckBusy.value &&
        !recoveryBusy.value &&
        !retryConflict.value &&
        items.value.length > 0 &&
        Boolean(selectedAddressId.value) &&
        confirmed.value &&
        (!attempt.value || retryMatches.value),
);
const totalProductAmount = computed(() => Number(preview.value?.totalProductAmount || 0));
const shippingFee = computed(() => Number(preview.value?.shippingFee || 0));
const totalAmount = computed(() => Number(preview.value?.totalAmount || 0));
const selectedAddressLabel = computed(() => {
    if (!selectedAddress.value) return '배송지를 선택해 주세요.';
    return `${selectedAddress.value.addressName} · ${selectedAddress.value.recipientName}`;
});

function previewRequest(target) {
    return target.orderType === 'CART'
        ? { orderType: 'CART', cartItemIds: [...target.cartItemIds] }
        : { orderType: 'DIRECT', items: target.items.map((item) => ({ ...item })) };
}

function chooseInitialAddress(result) {
    if (draft.value?.attempt?.addressId) {
        selectedAddressId.value = draft.value.attempt.addressId;
        return;
    }
    if (draft.value?.selectedAddressId) {
        const savedAddress = addresses.value.find(
            (address) => String(address.addressId) === String(draft.value.selectedAddressId),
        );
        if (savedAddress || addressesLoading.value) {
            selectedAddressId.value = draft.value.selectedAddressId;
            return;
        }
    }
    const current = addresses.value.find(
        (address) => String(address.addressId) === String(selectedAddressId.value),
    );
    if (current) return;
    selectedAddressId.value =
        result?.defaultAddress?.addressId ??
        addresses.value.find((address) => address.isDefault)?.addressId ??
        addresses.value[0]?.addressId ??
        null;
}

async function loadCheckout() {
    const version = ++previewVersion;
    const currentOwner = shop.member?.memberId;
    if (!draft.value || !currentOwner || String(currentOwner) !== String(ownerId)) return;
    previewLoading.value = true;
    addressesLoading.value = true;
    error.value = '';
    addressError.value = '';

    const [previewResult, addressResult] = await Promise.allSettled([
        api.previewOrder(previewRequest(draft.value)),
        api.getAddresses(),
    ]);
    if (version !== previewVersion || String(shop.member?.memberId) !== String(currentOwner))
        return;

    if (previewResult.status === 'fulfilled') {
        preview.value = previewResult.value;
        chooseInitialAddress(previewResult.value);
    } else {
        preview.value = null;
        error.value = orderErrorMessage(previewResult.reason);
        if (previewResult.reason?.status === 401) shop.clear();
    }

    if (addressResult.status === 'fulfilled') {
        addresses.value = Array.isArray(addressResult.value) ? addressResult.value : [];
        addressesLoaded.value = true;
        addressesLoading.value = false;
        if (previewResult.status === 'fulfilled') chooseInitialAddress(previewResult.value);
    } else {
        addresses.value = [];
        addressesLoaded.value = false;
        addressError.value = addressResult.reason?.message || '배송지 목록을 불러오지 못했습니다.';
        if (addressResult.reason?.status === 401) shop.clear();
    }

    previewLoading.value = false;
    addressesLoading.value = false;
}

async function navigateToRecoveredOrder(order, memberAtRequest = ownerId) {
    if (!order?.orderNumber || String(shop.member?.memberId) !== String(memberAtRequest))
        return false;
    if (draft.value?.orderType === 'CART') void shop.loadCart().catch(() => {});
    void shop.refreshProducts().catch(() => {});
    await router.replace(`/payment/pending/${encodeURIComponent(order.orderNumber)}`);
    clearCheckoutDraft();
    return true;
}

async function checkExistingOrder({ manual = false } = {}) {
    const currentAttempt = attempt.value;
    const memberAtRequest = ownerId;
    if (!currentAttempt?.orderRequestId || recoveryBusy.value) return { status: 'skipped' };
    const version = ++recoveryVersion;
    recoveryBusy.value = true;
    recoveryStatus.value = '';
    recoveryError.value = '';
    try {
        const result = await recoverOrderRequest(
            api.getOrderByRequestId,
            currentAttempt.orderRequestId,
        );
        if (
            version !== recoveryVersion ||
            attempt.value !== currentAttempt ||
            String(shop.member?.memberId) !== String(memberAtRequest)
        ) {
            return { status: 'stale' };
        }
        if (result.status === 'found') {
            await navigateToRecoveredOrder(result.order, memberAtRequest);
            return result;
        }
        recoveryStatus.value = result.status;
        recoveryError.value = result.error?.message || '';
        if (result.error?.status === 401) {
            shop.clear();
            return result;
        }
        if (result.status === 'not-found') {
            recoveryMessage.value = manual
                ? '요청 ID로 주문을 찾지 못했습니다. 서버 처리가 늦을 수 있으니 같은 요청 ID를 유지합니다.'
                : '저장된 주문 요청의 결과를 아직 찾지 못했습니다. 자동으로 새 주문을 만들지 않았습니다.';
        } else {
            recoveryMessage.value =
                '주문 결과 조회가 원활하지 않습니다. 잠시 후 주문 결과를 다시 확인해 주세요.';
        }
        return result;
    } finally {
        if (version === recoveryVersion) recoveryBusy.value = false;
    }
}

function orderErrorMessage(requestError) {
    const messages = {
        ORDER_CART_ITEM_NOT_FOUND:
            '선택한 장바구니 상품이 변경되었습니다. 장바구니에서 다시 선택해 주세요.',
        ORDER_ADDRESS_NOT_FOUND: '선택한 배송지를 찾을 수 없습니다. 배송지를 다시 선택해 주세요.',
        PRODUCT_OPTION_NOT_FOUND: '상품 옵션을 찾을 수 없습니다. 상품을 다시 확인해 주세요.',
        PRODUCT_NOT_ON_SALE: '판매가 중단된 상품이 포함되어 있습니다.',
        PRODUCT_OPTION_INACTIVE: '현재 판매하지 않는 옵션이 포함되어 있습니다.',
        PRODUCT_OUT_OF_STOCK: '품절된 상품이 포함되어 있습니다.',
        INSUFFICIENT_STOCK: '현재 재고가 부족합니다. 상품을 다시 확인해 주세요.',
        ORDER_TOTAL_CHANGED: '상품 가격이 변경되었습니다. 새 주문 금액을 확인해 주세요.',
        ORDER_REQUEST_CONFLICT:
            '이전 주문 요청과 내용이 일치하지 않습니다. 중복 주문을 막기 위해 자동으로 다시 주문하지 않았습니다.',
        INVALID_INPUT: '주문 정보를 확인해 주세요.',
    };
    if (requestError?.code === 'NETWORK_ERROR' || requestError?.status === 0) {
        return '서버 응답을 확인하지 못했습니다. 주문이 생성되었을 수 있으므로 같은 요청으로 다시 확인해 주세요.';
    }
    if (requestError?.status >= 500) {
        return '서버에서 주문 결과를 확인하지 못했습니다. 같은 요청으로 다시 확인해 주세요.';
    }
    return (
        messages[requestError?.code] || requestError?.message || '주문 요청을 처리하지 못했습니다.'
    );
}

async function verifyRetryRequest() {
    const currentAttempt = attempt.value;
    if (!currentAttempt) {
        retryMatches.value = false;
        retryCheckBusy.value = false;
        return;
    }

    const version = ++retryVersion;
    retryCheckBusy.value = true;
    retryMatches.value = false;
    try {
        const payload = createOrderPayload({
            draft: draft.value,
            orderRequestId: currentAttempt.orderRequestId,
            addressId: currentAttempt.addressId,
            deliveryRequest: deliveryRequest.value,
            expectedTotalAmount: preview.value?.totalAmount,
        });
        const fingerprint = await orderRequestFingerprint(payload);
        if (version === retryVersion && attempt.value === currentAttempt) {
            retryMatches.value = fingerprint === currentAttempt.requestFingerprint;
        }
    } catch {
        if (version === retryVersion) retryMatches.value = false;
    } finally {
        if (version === retryVersion) retryCheckBusy.value = false;
    }
}

watch([attempt, deliveryRequest, draft, totalAmount], () => void verifyRetryRequest());
watch([selectedAddressId, deliveryChoice, customDeliveryRequest], () => {
    confirmed.value = false;
});

onMounted(async () => {
    if (isMock) {
        error.value = '실제 주문서는 실제 API 모드에서 사용할 수 있습니다.';
        return;
    }
    ownerId = shop.member?.memberId;
    draft.value = readCheckoutDraft(ownerId);
    if (!draft.value) {
        error.value = '주문할 상품 정보가 없습니다. 상품 또는 장바구니에서 다시 시작해 주세요.';
        return;
    }
    if (draft.value.attempt) {
        const recovery = await checkExistingOrder();
        if (recovery.status === 'found' || recovery.status === 'stale') return;
    }
    void loadCheckout();
});

function selectAddress(address) {
    if (isRetry.value) return;
    selectedAddressId.value = address.addressId;
    const nextDraft = { ...draft.value, selectedAddressId: Number(address.addressId) };
    draft.value = nextDraft;
    writeCheckoutDraft(nextDraft);
    addressPickerOpen.value = false;
}

function imageKey(item) {
    return String(item.cartItemId || item.productOptionId);
}

function imageFailed(item) {
    const key = imageKey(item);
    if (!failedImageIds.value.includes(key)) failedImageIds.value = [...failedImageIds.value, key];
}

function openAddressForm(address = null) {
    if (isRetry.value) return;
    editingAddress.value = address ? { ...address } : null;
    addressModalOpen.value = true;
}

async function addressSaved(savedAddress) {
    addressModalOpen.value = false;
    editingAddress.value = null;
    notice.value = '배송지를 저장했습니다.';
    addressesLoading.value = true;
    addressError.value = '';
    const memberAtRequest = ownerId;
    try {
        const result = await api.getAddresses();
        if (String(shop.member?.memberId) !== String(memberAtRequest)) return;
        addresses.value = Array.isArray(result) ? result : [];
        addressesLoaded.value = true;
        selectedAddressId.value =
            savedAddress?.addressId ??
            addresses.value.find((item) => item.isDefault)?.addressId ??
            null;
        const nextDraft = { ...draft.value, selectedAddressId: selectedAddressId.value };
        draft.value = nextDraft;
        writeCheckoutDraft(nextDraft);
    } catch (requestError) {
        if (savedAddress) {
            addresses.value = [
                savedAddress,
                ...addresses.value.filter(
                    (address) => String(address.addressId) !== String(savedAddress.addressId),
                ),
            ];
            addressesLoaded.value = true;
            selectedAddressId.value = savedAddress.addressId;
        }
        addressError.value = requestError.message || '배송지 목록을 새로고침하지 못했습니다.';
        if (requestError.status === 401) shop.clear();
    } finally {
        addressesLoading.value = false;
    }
}

async function submitOrder() {
    if (!canSubmit.value) return;
    const memberAtRequest = ownerId;
    const currentAttempt = attempt.value;
    let payload;

    if (currentAttempt) {
        const recovery = await checkExistingOrder({ manual: true });
        if (recovery.status !== 'not-found') return;
        if (String(shop.member?.memberId) !== String(memberAtRequest)) return;
        payload = createOrderPayload({
            draft: draft.value,
            orderRequestId: currentAttempt.orderRequestId,
            addressId: currentAttempt.addressId,
            deliveryRequest: deliveryRequest.value,
            expectedTotalAmount: preview.value?.totalAmount,
        });
        const fingerprint = await orderRequestFingerprint(payload).catch(() => null);
        if (fingerprint !== currentAttempt.requestFingerprint) {
            retryMatches.value = false;
            error.value = '이전 요청과 입력 내용이 일치하지 않아 주문을 다시 보내지 않았습니다.';
            return;
        }
    } else {
        let orderRequestId;
        let requestFingerprint;
        try {
            orderRequestId = createOrderRequestId();
            payload = createOrderPayload({
                draft: draft.value,
                orderRequestId,
                addressId: selectedAddressId.value,
                deliveryRequest: deliveryRequest.value,
                expectedTotalAmount: preview.value.totalAmount,
            });
            requestFingerprint = await orderRequestFingerprint(payload);
        } catch (requestError) {
            error.value = requestError.message || '주문 요청을 안전하게 준비하지 못했습니다.';
            return;
        }
        const nextDraft = {
            ...draft.value,
            attempt: {
                orderRequestId,
                addressId: Number(selectedAddressId.value),
                requestFingerprint,
            },
        };
        if (!writeCheckoutDraft(nextDraft)) {
            error.value =
                '주문 재시도 정보를 안전하게 저장하지 못했습니다. 브라우저 저장 공간을 확인해 주세요.';
            return;
        }
        draft.value = nextDraft;
    }

    submitting.value = true;
    error.value = '';
    retryConflict.value = false;
    try {
        const result = await api.createOrder(payload);
        if (String(shop.member?.memberId) !== String(memberAtRequest)) return;
        if (!result?.orderNumber)
            throw new Error(
                '주문번호를 응답에서 확인하지 못했습니다. 같은 요청으로 다시 확인해 주세요.',
            );

        if (draft.value.orderType === 'CART') void shop.loadCart().catch(() => {});
        void shop.refreshProducts().catch(() => {});
        await router.replace(`/payment/pending/${encodeURIComponent(result.orderNumber)}`);
        clearCheckoutDraft();
    } catch (requestError) {
        if (String(shop.member?.memberId) !== String(memberAtRequest)) return;
        error.value = orderErrorMessage(requestError);
        if (requestError.status === 401) {
            shop.clear();
            return;
        }
        if (requestError.code === 'ORDER_REQUEST_CONFLICT') {
            const recovery = await checkExistingOrder({ manual: true });
            if (recovery.status === 'found') return;
            retryConflict.value = true;
            error.value = orderErrorMessage(requestError);
            return;
        }
        if (requestError.code === 'ORDER_TOTAL_CHANGED') {
            const changedMessage = orderErrorMessage(requestError);
            const nextDraft = { ...draft.value, attempt: null };
            draft.value = nextDraft;
            writeCheckoutDraft(nextDraft);
            confirmed.value = false;
            await loadCheckout();
            notice.value = changedMessage;
            return;
        }
        if (requestError.status > 0 && requestError.status < 500) {
            const knownFailureMessage = orderErrorMessage(requestError);
            const nextDraft = { ...draft.value, attempt: null };
            draft.value = nextDraft;
            writeCheckoutDraft(nextDraft);
            confirmed.value = false;
            if (requestError.status === 404 || requestError.status === 409) {
                await loadCheckout();
                notice.value = knownFailureMessage;
            }
            return;
        }
        const originalMessage = orderErrorMessage(requestError);
        const recovery = await checkExistingOrder();
        if (recovery.status !== 'found') {
            error.value =
                recovery.status === 'not-found'
                    ? `${originalMessage} 요청 ID로 주문을 찾지 못했지만, 동일 요청 ID를 유지했습니다. 결과를 다시 확인한 뒤 명시적으로 같은 요청을 재시도할 수 있습니다.`
                    : `${originalMessage} 주문 생성 여부는 아직 확인되지 않았습니다. 새 주문을 보내지 않았습니다.`;
        }
    } finally {
        submitting.value = false;
    }
}

function leaveCheckout() {
    if (isRetry.value) {
        notice.value =
            '이전 주문 요청 결과가 아직 확인되지 않았습니다. 중복 주문을 막기 위해 요청 식별자를 유지합니다.';
    }
    void router.push(draft.value?.orderType === 'DIRECT' ? '/products' : '/cart');
}

function discardUnresolvedRequest() {
    if (!attempt.value) return;
    const confirmedDiscard = globalThis.confirm?.(
        '요청 ID 조회에서도 주문을 찾지 못했습니다. 다만 기존 POST가 늦게 완료될 가능성이 있습니다.\n\n이 복구 기록을 지우고 새 주문을 시작하면 중복 주문과 재고 확보가 발생할 수 있습니다. 이 작업은 서버 주문을 취소하지 않습니다. 정말 브라우저의 복구 기록을 지울까요?',
    );
    if (!confirmedDiscard) return;

    const returnPath = draft.value?.orderType === 'DIRECT' ? '/products' : '/cart';
    clearCheckoutDraft();
    draft.value = null;
    void router.replace(returnPath);
}

onBeforeUnmount(() => {
    previewVersion += 1;
    retryVersion += 1;
    recoveryVersion += 1;
});
</script>

<template>
    <div class="order-checkout-page">
        <PageHead eyebrow="CHECKOUT" title="주문서 작성" subtitle="주문 정보를 확인해 주세요." />

        <ol class="checkout-progress" aria-label="주문 단계">
            <li>장바구니</li>
            <li aria-current="step">주문서 작성</li>
            <li>결제 대기</li>
            <li>주문 완료</li>
        </ol>

        <div
            v-if="(previewLoading || recoveryBusy) && !preview"
            class="loading"
            role="status"
            aria-busy="true"
        >
            <span class="spinner"></span>
            <p>
                {{
                    recoveryBusy
                        ? '기존 주문 요청 결과를 확인하고 있습니다.'
                        : '주문 정보를 확인하고 있습니다.'
                }}
            </p>
        </div>
        <section v-else-if="error && !preview" class="empty-state" role="alert">
            <h2>주문서를 불러오지 못했습니다.</h2>
            <p>{{ error }}</p>
            <div class="button-row">
                <button v-if="draft" class="btn" type="button" @click="loadCheckout">
                    다시 시도
                </button>
                <button class="btn btn-primary" type="button" @click="leaveCheckout">
                    이전 화면
                </button>
            </div>
        </section>
        <section v-else-if="!draft" class="empty-state">
            <h2>주문할 상품이 없습니다.</h2>
            <p>{{ error }}</p>
            <RouterLink class="btn btn-primary" to="/products">상품 둘러보기</RouterLink>
        </section>
        <div v-else class="order-checkout-layout">
            <div class="order-checkout-main">
                <section class="order-checkout-section">
                    <div class="checkout-section-heading">
                        <h2>배송지</h2>
                        <button
                            v-if="addresses.length && !isRetry"
                            class="text-button checkout-address-toggle"
                            type="button"
                            :aria-expanded="addressPickerOpen"
                            @click="addressPickerOpen = !addressPickerOpen"
                        >
                            {{ addressPickerOpen ? '닫기' : '배송지 변경' }}
                        </button>
                    </div>
                    <div
                        v-if="addressesLoading && addresses.length === 0"
                        class="muted"
                        role="status"
                    >
                        배송지를 불러오는 중입니다.
                    </div>
                    <div v-else-if="selectedAddress" class="checkout-address">
                        <div class="checkout-address-title">
                            <strong>{{ selectedAddress.addressName }}</strong>
                            <span v-if="selectedAddress.isDefault" class="address-default-badge"
                                >기본 배송지</span
                            >
                        </div>
                        <p>
                            {{ selectedAddress.recipientName }} ·
                            {{ selectedAddress.recipientPhone }}
                        </p>
                        <p>({{ selectedAddress.postalCode }}) {{ selectedAddress.address }}</p>
                        <p v-if="selectedAddress.addressDetail">
                            {{ selectedAddress.addressDetail }}
                        </p>
                        <button
                            v-if="!isRetry"
                            class="text-button checkout-edit-address"
                            type="button"
                            @click="openAddressForm(selectedAddress)"
                        >
                            배송지 수정
                        </button>
                    </div>
                    <div v-else class="empty-state checkout-no-address">
                        <p>등록된 배송지가 없습니다. 배송지를 등록한 뒤 주문할 수 있습니다.</p>
                        <button
                            class="btn btn-primary"
                            type="button"
                            :disabled="isRetry"
                            @click="openAddressForm()"
                        >
                            배송지 추가
                        </button>
                    </div>
                    <p v-if="addressError" class="error-text" role="alert">{{ addressError }}</p>
                    <p v-if="isRetry" class="notice warning" role="status">
                        이전 주문 요청의 결과가 확인되지 않았습니다. 같은 배송지와 요청 내용을
                        사용해 기존 요청을 확인합니다.
                    </p>
                    <div v-if="addressPickerOpen && !isRetry" class="checkout-address-picker">
                        <article
                            v-for="address in addresses"
                            :key="address.addressId"
                            class="checkout-address-choice"
                            :class="{
                                'is-selected':
                                    String(selectedAddressId) === String(address.addressId),
                            }"
                        >
                            <button
                                class="checkout-address-select"
                                type="button"
                                @click="selectAddress(address)"
                            >
                                <strong>{{ address.addressName }}</strong>
                                <span v-if="address.isDefault" class="address-default-badge"
                                    >기본 배송지</span
                                >
                                <span
                                    >{{ address.recipientName }} ·
                                    {{ address.recipientPhone }}</span
                                >
                                <span
                                    >({{ address.postalCode }}) {{ address.address }}
                                    {{ address.addressDetail || '' }}</span
                                >
                            </button>
                            <span class="checkout-address-choice-actions">
                                <button
                                    class="text-button"
                                    type="button"
                                    @click="selectAddress(address)"
                                >
                                    선택
                                </button>
                                <button
                                    class="text-button"
                                    type="button"
                                    @click="openAddressForm(address)"
                                >
                                    수정
                                </button>
                            </span>
                        </article>
                        <button class="btn" type="button" @click="openAddressForm()">
                            새 배송지 등록
                        </button>
                    </div>
                </section>

                <section class="order-checkout-section">
                    <h2>배송 요청사항</h2>
                    <label class="field">
                        <span class="sr-only">배송 요청사항 선택</span>
                        <select v-model="deliveryChoice" :disabled="submitting">
                            <option value="">배송 요청사항을 선택해 주세요</option>
                            <option value="문 앞에 놓아주세요">문 앞에 놓아주세요</option>
                            <option value="부재 시 경비실에 맡겨주세요">
                                부재 시 경비실에 맡겨주세요
                            </option>
                            <option value="부재 시 연락 부탁드립니다">
                                부재 시 연락 부탁드립니다
                            </option>
                            <option value="배송 전에 연락 부탁드립니다">
                                배송 전에 연락 부탁드립니다
                            </option>
                            <option value="custom">직접 입력</option>
                        </select>
                    </label>
                    <label v-if="deliveryChoice === 'custom'" class="field">
                        직접 입력
                        <textarea
                            v-model="customDeliveryRequest"
                            maxlength="255"
                            rows="3"
                            :disabled="submitting"
                        ></textarea>
                        <small>{{ customDeliveryRequest.length }} / 255자</small>
                    </label>
                    <p v-if="isRetry" class="muted small">
                        보안상 이전 요청 문구는 저장하지 않았습니다. 이전에 입력한 문구와 같은
                        항목을 선택하거나 직접 입력해 주세요.
                    </p>
                </section>

                <section class="order-checkout-section">
                    <div class="checkout-section-heading">
                        <h2>주문 상품</h2>
                        <span>{{ items.length }}개 상품</span>
                    </div>
                    <div
                        v-for="item in items"
                        :key="item.cartItemId || item.productOptionId"
                        class="checkout-order-item"
                    >
                        <div class="checkout-order-image">
                            <img
                                v-if="item.imageUrl && !failedImageIds.includes(imageKey(item))"
                                :src="item.imageUrl"
                                :alt="item.productName"
                                @error="imageFailed(item)"
                            />
                            <span
                                v-else
                                class="c-image-placeholder"
                                role="img"
                                aria-label="상품 이미지 없음"
                                >이미지 없음</span
                            >
                        </div>
                        <div class="checkout-order-item-info">
                            <strong>{{ item.productName }}</strong>
                            <p v-if="item.color && item.color !== 'DEFAULT'">
                                색상 {{ item.color }}
                            </p>
                            <p>사이즈 {{ item.size }} · {{ item.quantity }}개</p>
                            <small>{{ formatWon(item.unitPrice) }} / 개</small>
                        </div>
                        <strong class="checkout-order-item-total">{{
                            formatWon(item.totalPrice)
                        }}</strong>
                    </div>
                </section>

                <section class="order-checkout-section checkout-payment-note">
                    <h2>결제 안내</h2>
                    <p>
                        현재 결제 수단은 준비 중입니다. 주문 생성 후 결제 대기 상태와 남은 시간을
                        확인할 수 있습니다.
                    </p>
                </section>
            </div>

            <aside class="order-checkout-summary" aria-labelledby="checkout-summary-title">
                <h2 id="checkout-summary-title">결제 예정 금액</h2>
                <div class="total-row">
                    <span>상품 금액</span><strong>{{ formatWon(totalProductAmount) }}</strong>
                </div>
                <div class="total-row">
                    <span>배송비</span
                    ><strong>{{ shippingFee === 0 ? '무료배송' : formatWon(shippingFee) }}</strong>
                </div>
                <div class="total-row final">
                    <span>최종 결제 예정 금액</span><strong>{{ formatWon(totalAmount) }}</strong>
                </div>
                <p class="checkout-summary-address">{{ selectedAddressLabel }}</p>
                <label class="check-row checkout-confirm-row">
                    <input
                        v-model="confirmed"
                        type="checkbox"
                        :disabled="!items.length || !selectedAddressId || submitting"
                    />
                    주문 상품과 배송 정보를 확인했습니다.
                </label>
                <p class="checkout-reserve-note">
                    주문 생성 후 10분 동안 재고가 확보됩니다. 결제 대기 시간이 지나면 주문이 자동
                    만료됩니다.
                </p>
                <p
                    v-if="isRetry && !retryMatches && !retryCheckBusy"
                    class="error-text"
                    role="alert"
                >
                    이전 주문 요청의 금액 또는 배송 요청사항을 정확히 복원할 수 없습니다. 중복
                    주문을 막기 위해 다시 주문하지 않았습니다.
                </p>
                <p v-if="isRetry && recoveryMessage" class="notice" role="status">
                    {{ recoveryMessage }}
                </p>
                <p v-if="retryConflict" class="notice error" role="alert">{{ error }}</p>
                <p v-else-if="error" class="error-text" role="alert">{{ error }}</p>
                <p v-if="notice" class="notice" role="status">{{ notice }}</p>
                <button
                    v-if="isRetry"
                    class="text-button checkout-back-button"
                    type="button"
                    :disabled="recoveryBusy || submitting"
                    @click="checkExistingOrder({ manual: true })"
                >
                    {{ recoveryBusy ? '주문 결과 확인 중...' : '주문 결과 다시 확인' }}
                </button>
                <button
                    v-if="
                        isRetry &&
                        (retryConflict || !retryMatches) &&
                        recoveryStatus &&
                        !recoveryBusy
                    "
                    class="text-button checkout-back-button"
                    type="button"
                    :disabled="submitting"
                    @click="discardUnresolvedRequest"
                >
                    확인되지 않은 요청 기록 지우기
                </button>
                <button
                    class="btn btn-primary btn-wide"
                    type="button"
                    :disabled="!canSubmit"
                    @click="submitOrder"
                >
                    {{
                        submitting
                            ? '주문 처리 중...'
                            : isRetry
                              ? '같은 요청 ID로 주문 재시도'
                              : `${formatWon(totalAmount)} 주문하기`
                    }}
                </button>
                <button
                    class="text-button checkout-back-button"
                    type="button"
                    :disabled="submitting"
                    @click="leaveCheckout"
                >
                    {{
                        draft.orderType === 'DIRECT'
                            ? '상품 상세로 돌아가기'
                            : '장바구니로 돌아가기'
                    }}
                </button>
            </aside>
        </div>
    </div>

    <AddressFormModal
        :open="addressModalOpen"
        :address="editingAddress"
        :is-first="addressesLoaded && addresses.length === 0"
        @close="addressModalOpen = false"
        @saved="addressSaved"
    />
</template>
