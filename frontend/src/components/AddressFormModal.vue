<script setup>
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { api } from '../api/index.js';
import {
    formatAddressPhoneInput,
    mapKakaoPostcodeResult,
    validateAddressForm,
} from '../address-domain.js';
import { loadKakaoPostcode } from '../kakao-postcode.js';
import { useShop } from '../store.js';

const props = defineProps({
    open: { type: Boolean, default: false },
    address: { type: Object, default: null },
    isFirst: { type: Boolean, default: false },
});

const emit = defineEmits(['close', 'saved']);
const shop = useShop();
const form = ref(emptyForm());
const errors = ref({});
const busy = ref(false);
const searchBusy = ref(false);
const postcodeVisible = ref(false);
const postcodeError = ref('');
const error = ref('');
const firstInput = ref(null);
const detailInput = ref(null);
const postcodeRoot = ref(null);
let priorFocus = null;
let priorOverflow = '';

function emptyForm() {
    return {
        addressName: '',
        recipientName: '',
        recipientPhone: '',
        postalCode: '',
        address: '',
        addressDetail: '',
        isDefault: false,
    };
}

function resetForm() {
    const current = props.address;
    form.value = {
        addressName: current?.addressName || '',
        recipientName: current?.recipientName || shop.member?.name || shop.member?.nickname || '',
        recipientPhone: current?.recipientPhone
            ? formatAddressPhoneInput(current.recipientPhone)
            : formatAddressPhoneInput(shop.member?.phone || ''),
        postalCode: current?.postalCode || '',
        address: current?.address || '',
        addressDetail: current?.addressDetail || '',
        isDefault: current ? Boolean(current.isDefault) : Boolean(props.isFirst),
    };
    errors.value = {};
    error.value = '';
    postcodeError.value = '';
    postcodeVisible.value = false;
}

watch(
    () => [props.open, props.address?.addressId, props.isFirst],
    async ([open]) => {
        if (!open) {
            if (priorFocus) {
                document.body.style.overflow = priorOverflow;
                await nextTick();
                priorFocus?.focus?.();
                priorFocus = null;
            }
            return;
        }
        resetForm();
        priorFocus = document.activeElement;
        priorOverflow = document.body.style.overflow;
        document.body.style.overflow = 'hidden';
        await nextTick();
        firstInput.value?.focus();
    },
    { immediate: true },
);

async function findPostcode() {
    if (searchBusy.value || postcodeVisible.value) return;
    searchBusy.value = true;
    postcodeError.value = '';
    try {
        const Postcode = await loadKakaoPostcode();
        postcodeVisible.value = true;
        await nextTick();
        const postcode = new Postcode({
            width: '100%',
            height: '100%',
            onresize(size) {
                if (postcodeRoot.value && size?.height) {
                    postcodeRoot.value.style.height = `${Math.max(320, Number(size.height))}px`;
                }
            },
            oncomplete(data) {
                const result = mapKakaoPostcodeResult(data);
                form.value.postalCode = result.postalCode;
                form.value.address = result.address;
                postcodeVisible.value = false;
                void nextTick(() => detailInput.value?.focus());
            },
        });
        postcode.embed(postcodeRoot.value);
    } catch (requestError) {
        postcodeVisible.value = false;
        postcodeError.value = requestError.message || '주소 검색을 불러오지 못했습니다.';
    } finally {
        searchBusy.value = false;
    }
}

async function save() {
    if (busy.value) return;
    const memberId = shop.member?.memberId;
    if (!memberId) return;
    errors.value = validateAddressForm(form.value);
    if (Object.keys(errors.value).length) return;

    busy.value = true;
    error.value = '';
    const data = {
        addressName: form.value.addressName.trim(),
        recipientName: form.value.recipientName.trim(),
        recipientPhone: form.value.recipientPhone.trim(),
        postalCode: form.value.postalCode.trim(),
        address: form.value.address.trim(),
        addressDetail: form.value.addressDetail.trim() || null,
        isDefault: props.isFirst ? true : form.value.isDefault,
    };

    try {
        const result = props.address
            ? await api.updateAddress(props.address.addressId, data)
            : await api.createAddress(data);
        if (shop.member?.memberId === memberId && props.open) emit('saved', result);
    } catch (requestError) {
        if (requestError.status === 401 && shop.member?.memberId === memberId) shop.clear();
        if (shop.member?.memberId === memberId && props.open) {
            error.value = requestError.message || '배송지를 저장하지 못했습니다.';
        }
    } finally {
        busy.value = false;
    }
}

function close() {
    if (!busy.value) emit('close');
}

function trapFocus(event) {
    const dialog = event.currentTarget;
    const focusable = [
        ...dialog.querySelectorAll(
            'button:not(:disabled), input:not(:disabled), [tabindex]:not([tabindex="-1"])',
        ),
    ].filter((element) => element.getClientRects().length > 0);
    if (!focusable.length) {
        event.preventDefault();
        dialog.focus();
        return;
    }
    const first = focusable[0];
    const last = focusable.at(-1);
    if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
    }
}

onBeforeUnmount(() => {
    document.body.style.overflow = priorOverflow;
});
</script>

<template>
    <Teleport to="body">
        <div v-if="open" class="address-modal-backdrop" role="presentation" @click.self="close">
            <section
                class="address-modal panel"
                role="dialog"
                aria-modal="true"
                aria-labelledby="address-modal-title"
                @keydown.esc.stop.prevent="close"
                @keydown.tab="trapFocus"
            >
                <header class="address-modal-header">
                    <div>
                        <p class="eyebrow">DELIVERY ADDRESS</p>
                        <h2 id="address-modal-title">
                            {{ address ? '배송지 수정' : '배송지 등록' }}
                        </h2>
                    </div>
                    <button type="button" class="text-button" aria-label="닫기" @click="close">
                        닫기
                    </button>
                </header>

                <form class="address-form" @submit.prevent="save">
                    <div class="address-form-grid">
                        <div class="field address-form-field">
                            <div class="address-form-label-row">
                                <label class="address-form-label" for="address-name"
                                    >배송지명</label
                                >
                                <span class="required-mark">필수</span>
                            </div>
                            <input
                                id="address-name"
                                ref="firstInput"
                                v-model="form.addressName"
                                maxlength="50"
                                autocomplete="organization-title"
                                placeholder="집, 회사, 학교"
                                :aria-invalid="Boolean(errors.addressName)"
                            />
                            <small
                                v-if="errors.addressName"
                                class="address-field-error"
                                role="alert"
                                >{{ errors.addressName }}</small
                            >
                        </div>
                        <div class="field address-form-field">
                            <div class="address-form-label-row">
                                <label class="address-form-label" for="address-recipient-name"
                                    >수령인 이름</label
                                >
                                <span class="required-mark">필수</span>
                            </div>
                            <input
                                id="address-recipient-name"
                                v-model="form.recipientName"
                                maxlength="50"
                                autocomplete="name"
                                :aria-invalid="Boolean(errors.recipientName)"
                            />
                            <small
                                v-if="errors.recipientName"
                                class="address-field-error"
                                role="alert"
                                >{{ errors.recipientName }}</small
                            >
                        </div>
                        <div class="field address-form-field">
                            <div class="address-form-label-row">
                                <label class="address-form-label" for="address-recipient-phone"
                                    >연락처</label
                                >
                                <span class="required-mark">필수</span>
                            </div>
                            <input
                                id="address-recipient-phone"
                                :value="form.recipientPhone"
                                type="tel"
                                inputmode="tel"
                                maxlength="20"
                                autocomplete="tel"
                                placeholder="010-1234-5678"
                                :aria-invalid="Boolean(errors.recipientPhone)"
                                @input="
                                    form.recipientPhone = formatAddressPhoneInput(
                                        $event.target.value,
                                    )
                                "
                            />
                            <small
                                v-if="errors.recipientPhone"
                                class="address-field-error"
                                role="alert"
                                >{{ errors.recipientPhone }}</small
                            >
                        </div>
                        <div class="field address-form-field address-postal-field">
                            <div class="address-form-label-row">
                                <label class="address-form-label" for="address-postal-code"
                                    >우편번호</label
                                >
                                <span class="required-mark">필수</span>
                            </div>
                            <div class="address-postal-row">
                                <input
                                    id="address-postal-code"
                                    v-model="form.postalCode"
                                    inputmode="numeric"
                                    maxlength="5"
                                    autocomplete="postal-code"
                                    :aria-invalid="Boolean(errors.postalCode)"
                                />
                                <button
                                    type="button"
                                    class="btn"
                                    :disabled="searchBusy"
                                    @click="findPostcode"
                                >
                                    {{ searchBusy ? '불러오는 중' : '우편번호 찾기' }}
                                </button>
                            </div>
                            <small
                                v-if="errors.postalCode"
                                class="address-field-error"
                                role="alert"
                                >{{ errors.postalCode }}</small
                            >
                        </div>
                    </div>

                    <div class="field address-form-field">
                        <div class="address-form-label-row">
                            <label class="address-form-label" for="address-line">기본 주소</label>
                            <span class="required-mark">필수</span>
                        </div>
                        <input
                            id="address-line"
                            v-model="form.address"
                            maxlength="255"
                            autocomplete="street-address"
                            :aria-invalid="Boolean(errors.address)"
                        />
                        <small v-if="errors.address" class="address-field-error" role="alert">{{
                            errors.address
                        }}</small>
                    </div>
                    <div class="field address-form-field">
                        <div class="address-form-label-row">
                            <label class="address-form-label" for="address-line-detail"
                                >상세 주소</label
                            >
                            <span class="required-mark">선택</span>
                        </div>
                        <input
                            id="address-line-detail"
                            ref="detailInput"
                            v-model="form.addressDetail"
                            maxlength="255"
                            autocomplete="address-line2"
                            placeholder="동, 호수 등"
                            :aria-invalid="Boolean(errors.addressDetail)"
                        />
                        <small
                            v-if="errors.addressDetail"
                            class="address-field-error"
                            role="alert"
                            >{{ errors.addressDetail }}</small
                        >
                    </div>

                    <p v-if="isFirst" class="address-form-note">
                        첫 배송지는 자동으로 기본 배송지로 등록됩니다.
                    </p>
                    <label v-else class="check-row address-default-check">
                        <input
                            v-model="form.isDefault"
                            type="checkbox"
                            :disabled="Boolean(address?.isDefault)"
                        />
                        기본 배송지로 설정
                    </label>
                    <p v-if="address?.isDefault" class="muted small">
                        기본 배송지는 다른 배송지를 기본 배송지로 지정해야 해제할 수 있습니다.
                    </p>

                    <div v-if="postcodeVisible" class="address-postcode-wrap">
                        <div
                            ref="postcodeRoot"
                            class="address-postcode-frame"
                            aria-label="카카오 우편번호 검색"
                        />
                        <button type="button" class="text-button" @click="postcodeVisible = false">
                            주소 검색 닫기
                        </button>
                    </div>
                    <div v-if="postcodeError" class="address-postcode-error" role="alert">
                        <p>{{ postcodeError }}</p>
                        <button type="button" class="text-button" @click="findPostcode">
                            다시 시도
                        </button>
                        <p class="muted small">
                            우편번호와 주소를 직접 입력해도 저장할 수 있습니다.
                        </p>
                    </div>
                    <p v-if="error" class="address-form-error" role="alert">{{ error }}</p>

                    <footer class="address-modal-actions">
                        <button type="button" class="btn" :disabled="busy" @click="close">
                            취소
                        </button>
                        <button type="submit" class="btn btn-primary" :disabled="busy">
                            {{ busy ? '저장 중' : '저장' }}
                        </button>
                    </footer>
                </form>
            </section>
        </div>
    </Teleport>
</template>
