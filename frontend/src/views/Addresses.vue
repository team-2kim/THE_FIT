<script setup>
import { onBeforeUnmount, ref, watch } from 'vue';
import { api } from '../api/index.js';
import { formatAddressPhoneInput, sortAddresses } from '../address-domain.js';
import AccountLayout from '../components/AccountLayout.vue';
import AddressFormModal from '../components/AddressFormModal.vue';
import PageHead from '../components/PageHead.vue';
import { useShop } from '../store.js';

const shop = useShop();
const addresses = ref([]);
const loading = ref(true);
const error = ref('');
const notice = ref('');
const actionKey = ref('');
const modalOpen = ref(false);
const editingAddress = ref(null);
let requestVersion = 0;

async function loadAddresses(showLoading = false) {
    const memberId = shop.member?.memberId;
    if (!memberId) {
        addresses.value = [];
        loading.value = false;
        return false;
    }

    const version = ++requestVersion;
    if (showLoading) loading.value = true;
    error.value = '';
    try {
        const result = await api.getAddresses();
        if (version !== requestVersion || shop.member?.memberId !== memberId) return false;
        addresses.value = sortAddresses(Array.isArray(result) ? result : []);
        return true;
    } catch (requestError) {
        if (version !== requestVersion || shop.member?.memberId !== memberId) return false;
        if (requestError.status === 401) shop.clear();
        error.value = requestError.message || '배송지 목록을 불러오지 못했습니다.';
        return false;
    } finally {
        if (version === requestVersion && shop.member?.memberId === memberId && showLoading) {
            loading.value = false;
        }
    }
}

watch(
    () => shop.member?.memberId,
    (memberId) => {
        requestVersion += 1;
        addresses.value = [];
        editingAddress.value = null;
        modalOpen.value = false;
        actionKey.value = '';
        notice.value = '';
        error.value = '';
        loading.value = Boolean(memberId);
        if (memberId) void loadAddresses(true);
        else loading.value = false;
    },
    { immediate: true },
);

function addAddress() {
    editingAddress.value = null;
    modalOpen.value = true;
}

function editAddress(address) {
    editingAddress.value = { ...address };
    modalOpen.value = true;
}

async function handleSaved() {
    modalOpen.value = false;
    editingAddress.value = null;
    notice.value = '배송지 정보를 저장했습니다.';
    await loadAddresses();
}

async function setDefault(address) {
    if (actionKey.value) return;
    const memberId = shop.member?.memberId;
    if (!memberId) return;
    actionKey.value = `default-${address.addressId}`;
    notice.value = '';
    error.value = '';
    try {
        await api.setDefaultAddress(address.addressId);
        if (shop.member?.memberId !== memberId) return;
        addresses.value = sortAddresses(
            addresses.value.map((item) => ({
                ...item,
                isDefault: item.addressId === address.addressId,
            })),
        );
        notice.value = '기본 배송지를 변경했습니다.';
        await loadAddresses();
    } catch (requestError) {
        if (shop.member?.memberId !== memberId) return;
        if (requestError.status === 401) shop.clear();
        error.value = requestError.message || '기본 배송지를 변경하지 못했습니다.';
    } finally {
        if (shop.member?.memberId === memberId) actionKey.value = '';
    }
}

async function removeAddress(address) {
    if (actionKey.value) return;
    if (!window.confirm(`${address.addressName} 배송지를 삭제할까요?`)) return;

    const memberId = shop.member?.memberId;
    if (!memberId) return;
    actionKey.value = `delete-${address.addressId}`;
    notice.value = '';
    error.value = '';
    try {
        await api.deleteAddress(address.addressId);
        if (shop.member?.memberId !== memberId) return;
        addresses.value = addresses.value.filter((item) => item.addressId !== address.addressId);
        notice.value = '배송지를 삭제했습니다.';
        await loadAddresses();
    } catch (requestError) {
        if (shop.member?.memberId !== memberId) return;
        if (requestError.status === 401) shop.clear();
        error.value = requestError.message || '배송지를 삭제하지 못했습니다.';
    } finally {
        if (shop.member?.memberId === memberId) actionKey.value = '';
    }
}

onBeforeUnmount(() => {
    requestVersion += 1;
});
</script>

<template>
    <PageHead
        eyebrow="MY ACCOUNT"
        title="배송지 관리"
        subtitle="자주 사용하는 배송지를 등록하고 관리하세요."
    />

    <AccountLayout>
        <section class="address-book" aria-labelledby="address-book-title">
            <header class="address-book-header">
                <div>
                    <p class="eyebrow">DELIVERY</p>
                    <h2 id="address-book-title">내 배송지</h2>
                    <p class="muted small">기본 배송지는 주문서에서 먼저 선택됩니다.</p>
                </div>
                <button
                    type="button"
                    class="btn btn-primary"
                    :disabled="loading"
                    @click="addAddress"
                >
                    배송지 등록
                </button>
            </header>

            <p v-if="notice" class="address-notice" role="status" aria-live="polite">
                {{ notice }}
            </p>
            <div v-if="error" class="address-list-error" role="alert">
                <span>{{ error }}</span>
                <button type="button" class="text-button" @click="loadAddresses(true)">
                    다시 시도
                </button>
            </div>
            <div v-if="loading" class="address-list-loading" role="status" aria-live="polite">
                <span class="spinner" aria-hidden="true" />
                <span>배송지를 불러오는 중</span>
            </div>
            <div v-else-if="!error && !addresses.length" class="empty-state address-empty-state">
                <h2>등록된 배송지가 없습니다.</h2>
                <p>배송지를 등록하면 주문할 때 빠르게 선택할 수 있어요.</p>
                <button type="button" class="btn btn-primary" @click="addAddress">
                    배송지 등록
                </button>
            </div>
            <div v-else-if="addresses.length" class="address-list">
                <article
                    v-for="address in addresses"
                    :key="address.addressId"
                    class="address-card"
                    :class="{ 'address-card-default': address.isDefault }"
                >
                    <div class="address-card-main">
                        <div class="address-card-title">
                            <h3>{{ address.addressName }}</h3>
                            <span v-if="address.isDefault" class="address-default-badge"
                                >기본 배송지</span
                            >
                        </div>
                        <p class="address-recipient">
                            {{ address.recipientName }} <span>·</span>
                            {{ formatAddressPhoneInput(address.recipientPhone) }}
                        </p>
                        <p class="address-lines">
                            <span class="address-postal-code">{{ address.postalCode }}</span>
                            {{ address.address }}
                            <span v-if="address.addressDetail">, {{ address.addressDetail }}</span>
                        </p>
                    </div>
                    <div class="address-card-actions">
                        <button
                            v-if="!address.isDefault"
                            type="button"
                            class="text-button"
                            :disabled="Boolean(actionKey)"
                            @click="setDefault(address)"
                        >
                            {{
                                actionKey === `default-${address.addressId}`
                                    ? '변경 중'
                                    : '기본 배송지 설정'
                            }}
                        </button>
                        <button
                            type="button"
                            class="text-button"
                            :disabled="Boolean(actionKey)"
                            @click="editAddress(address)"
                        >
                            수정
                        </button>
                        <button
                            type="button"
                            class="text-button address-delete-button"
                            :disabled="Boolean(actionKey)"
                            @click="removeAddress(address)"
                        >
                            {{ actionKey === `delete-${address.addressId}` ? '삭제 중' : '삭제' }}
                        </button>
                    </div>
                </article>
            </div>
        </section>
    </AccountLayout>

    <AddressFormModal
        :open="modalOpen"
        :address="editingAddress"
        :is-first="!editingAddress && addresses.length === 0"
        @close="modalOpen = false"
        @saved="handleSaved"
    />
</template>
