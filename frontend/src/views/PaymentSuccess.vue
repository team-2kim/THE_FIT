<script setup>
import { onBeforeUnmount, ref } from 'vue';
import { useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { formatSeoulDate, formatWon, isOrderStatusPollingComplete } from '../api/order-domain.js';
import { getAccessToken } from '../api/token.js';
import { createOrderStatusPoller } from '../order-status-poller.js';
import {
    cleanPaymentRedirectUrl,
    confirmTossCallbackOnce,
    isConfirmedPaymentResponse,
    maskRecipientPhone,
    parsePaymentContext,
    parseTossSuccessQuery,
    paymentStatusMessage,
    paymentItemImageUrl,
} from '../payment-domain.js';
import { useShop } from '../store.js';

const router = useRouter();
const shop = useShop();
const context =
    typeof window === 'undefined'
        ? { flow: 'mobile', orderNumber: null }
        : parsePaymentContext(window.location.search);
const callback =
    typeof window === 'undefined'
        ? { valid: false }
        : parseTossSuccessQuery(window.location.search);
const callbackParamsPresent =
    typeof window !== 'undefined' &&
    ['paymentKey', 'orderId', 'amount'].some((key) =>
        new URLSearchParams(window.location.search).has(key),
    );
const flow = context.flow;
const orderNumber = ref(context.orderNumber || '');
const status = ref(null);
const detail = ref(null);
const loading = ref(true);
const pending = ref(false);
const error = ref('');
const detailError = ref('');
const failedImageIndexes = ref([]);
const now = ref(Date.now());
let poller = null;
let ticker = null;
let generation = 0;
let cartSyncStarted = false;

if (typeof window !== 'undefined') {
    cleanPaymentRedirectUrl(window.location, window.history, '/pay/success', context);
}

const isPaid = () =>
    status.value?.orderStatus === 'PAID' &&
    (flow !== 'mobile' || status.value?.paymentStatus === 'DONE');

function stopActivity() {
    poller?.stop();
    poller = null;
    if (ticker) clearInterval(ticker);
    ticker = null;
}

async function syncShopAfterPayment() {
    if (cartSyncStarted || flow !== 'pc' || isMock) return;
    cartSyncStarted = true;
    try {
        if (!shop.member && getAccessToken()) shop.member = await api.me();
        if (!shop.member) return;
        await Promise.allSettled([shop.loadCart(), shop.refreshProducts()]);
    } catch {
        // A successful payment stays successful when optional client refreshes fail.
    }
}

async function loadDetail(version) {
    if (!orderNumber.value || version !== generation) return;
    try {
        detail.value =
            flow === 'pc' ? await api.getOrder(orderNumber.value) : await api.getMobilePayment();
        failedImageIndexes.value = [];
        detailError.value = '';
    } catch {
        if (version === generation) detailError.value = '주문 상세 정보를 불러오지 못했습니다.';
    }
}

function acceptStatus(next, version) {
    if (version !== generation || !next) return false;
    if (
        flow === 'mobile' &&
        context.orderNumber &&
        next.orderNumber &&
        next.orderNumber !== context.orderNumber
    ) {
        status.value = null;
        pending.value = false;
        error.value = 'QR로 연 주문과 모바일 결제 세션의 주문이 일치하지 않습니다.';
        stopActivity();
        return false;
    }
    status.value = next;
    if (next.orderNumber) orderNumber.value = next.orderNumber;
    if (isPaid()) {
        pending.value = false;
        void syncShopAfterPayment();
        void loadDetail(version);
    }
    return true;
}

async function fetchStatus(version) {
    const result =
        flow === 'pc' && orderNumber.value
            ? await api.getOrderStatus(orderNumber.value)
            : await api.getMobilePaymentStatus();
    if (version === generation && !acceptStatus(result, version)) {
        throw Object.assign(new Error('QR 주문과 모바일 세션이 일치하지 않습니다.'), {
            status: 403,
            code: 'PAYMENT_SESSION_ORDER_MISMATCH',
        });
    }
    return result;
}

function startPolling(version) {
    stopActivity();
    if (isOrderStatusPollingComplete(status.value?.orderStatus)) return;
    poller = createOrderStatusPoller({
        fetchStatus: () => fetchStatus(version),
        onStatus: (next) => acceptStatus(next, version),
        onError: () => {
            if (version === generation)
                error.value = '결제 상태를 확인할 수 없습니다. 잠시 후 다시 확인합니다.';
        },
    });
    poller.start({ immediate: false });
}

async function checkServerStatus(version) {
    if (version !== generation || (flow === 'mobile' && !orderNumber.value && !callback.valid))
        return null;
    try {
        const result = await fetchStatus(version);
        if (version !== generation) return result;
        error.value = '';
        pending.value = ['PENDING_PAYMENT', 'PAYMENT_PROCESSING'].includes(result?.orderStatus);
        if (!isOrderStatusPollingComplete(result?.orderStatus)) startPolling(version);
        else stopActivity();
        return result;
    } catch (statusError) {
        if (version === generation) {
            error.value =
                statusError.status === 401
                    ? '모바일 결제 세션이 만료되어 서버에서 주문 상태를 확인할 수 없습니다.'
                    : statusError.code === 'PAYMENT_SESSION_ORDER_MISMATCH'
                      ? 'QR 결제 주문과 모바일 세션이 일치하지 않아 주문을 표시하지 않았습니다.'
                      : '결제 결과를 서버에서 확인하지 못했습니다. 잠시 후 다시 확인해 주세요.';
        }
        return null;
    }
}

async function initialize() {
    const version = ++generation;
    stopActivity();
    loading.value = true;
    error.value = '';
    if (isMock) {
        error.value = '실제 결제 확인은 실제 API 모드에서만 사용할 수 있습니다.';
        loading.value = false;
        return;
    }

    if (callbackParamsPresent && !callback.valid) {
        error.value = '결제 결과 값이 올바르지 않습니다. 서버 주문 상태를 확인합니다.';
    } else if (callback.valid) {
        pending.value = true;
        try {
            const confirmation = await confirmTossCallbackOnce(
                callback,
                (data) => api.confirmPayment(data, { mobileSession: flow === 'mobile' }),
                flow,
            );
            if (version !== generation) return;
            if (isConfirmedPaymentResponse(confirmation)) {
                acceptStatus(confirmation.data, version);
            } else {
                if (confirmation.data?.orderNumber)
                    orderNumber.value = confirmation.data.orderNumber;
                await checkServerStatus(version);
            }
        } catch {
            // An uncertain confirmation is resolved by status only; approval is never resent here.
            await checkServerStatus(version);
        }
    } else if (flow === 'pc' && !orderNumber.value) {
        error.value = '주문번호를 확인할 수 없습니다. 주문 상태를 조회할 수 없습니다.';
    } else {
        await checkServerStatus(version);
    }

    if (version === generation) {
        ticker = setInterval(() => {
            now.value = Date.now();
        }, 1000);
        loading.value = false;
    }
}

function retryStatus() {
    error.value = '';
    if (poller) void poller.checkNow();
    else void checkServerStatus(generation);
}

function shopping() {
    void router.replace('/products');
}

function myPage() {
    void router.replace('/mypage');
}

function imageFailed(index) {
    if (!failedImageIndexes.value.includes(index)) {
        failedImageIndexes.value = [...failedImageIndexes.value, index];
    }
}

function itemImageUrl(item, index) {
    return paymentItemImageUrl(item, failedImageIndexes.value.includes(index));
}

function paymentRemaining() {
    const expiresAt = Date.parse(
        status.value?.paymentExpiresAt || detail.value?.paymentExpiresAt || '',
    );
    return Number.isFinite(expiresAt)
        ? Math.max(0, Math.ceil((expiresAt - now.value) / 1000))
        : null;
}

function countdown() {
    const seconds = paymentRemaining();
    if (seconds === null) return '--:--';
    return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;
}

function visibilityChanged() {
    now.value = Date.now();
    if (!document.hidden) void poller?.checkNow();
}

if (typeof document !== 'undefined')
    document.addEventListener('visibilitychange', visibilityChanged);

void initialize();

onBeforeUnmount(() => {
    generation += 1;
    stopActivity();
    if (typeof document !== 'undefined')
        document.removeEventListener('visibilitychange', visibilityChanged);
});
</script>

<template>
    <main
        class="payment-result-page"
        :class="{ 'is-compact': flow === 'mobile' }"
        aria-live="polite"
    >
        <a class="payment-result-logo" href="/" aria-label="THE FIT 홈">THE FIT<span>.</span></a>
        <div v-if="loading" class="payment-result-state" role="status" aria-busy="true">
            <span class="spinner"></span>
            <p>결제 결과를 서버에서 확인하고 있습니다.</p>
        </div>
        <template v-else>
            <section class="payment-result-state" :class="{ 'is-success': isPaid() }">
                <span v-if="isPaid()" class="payment-success-mark" aria-hidden="true">✓</span>
                <p class="eyebrow">{{ isPaid() ? 'PAYMENT COMPLETE' : 'PAYMENT CHECK' }}</p>
                <h1>
                    {{
                        isPaid()
                            ? '결제가 완료되었습니다.'
                            : pending
                              ? '결제 결과 확인 중'
                              : '결제 상태를 확인해 주세요.'
                    }}
                </h1>
                <p v-if="isPaid()">
                    {{
                        flow === 'mobile'
                            ? '주문해 주셔서 감사합니다. PC에서도 결제 결과를 확인할 수 있습니다.'
                            : '주문해 주셔서 감사합니다.'
                    }}
                </p>
                <p v-else-if="status?.orderStatus === 'PAYMENT_PROCESSING'">
                    결과가 확인될 때까지 새 결제를 시작하지 마세요.
                </p>
                <p v-else-if="status?.orderStatus === 'PENDING_PAYMENT'">
                    주문은 결제 대기 상태입니다. 결제창 승인 결과를 확인하고 있습니다.
                </p>
                <p v-else-if="status">
                    {{ paymentStatusMessage(status.orderStatus, status.paymentStatus) }}
                </p>
                <p v-if="error" class="payment-result-error" role="alert">{{ error }}</p>
                <button v-if="error" class="btn" type="button" @click="retryStatus">
                    상태 다시 확인
                </button>
                <p v-if="orderNumber" class="payment-result-order-number">
                    주문번호 {{ orderNumber }}
                </p>
                <p v-if="isPaid() && flow === 'pc' && detail?.createdAt">
                    주문 일시 · {{ formatSeoulDate(detail.createdAt) }}
                </p>
                <p v-if="pending && paymentRemaining() !== null" class="payment-result-countdown">
                    남은 결제 시간 {{ countdown() }}
                </p>
            </section>

            <div v-if="isPaid()" class="payment-result-layout">
                <div class="payment-result-main">
                    <section class="payment-result-items" aria-label="주문 상품">
                        <h2>주문 상품</h2>
                        <p v-if="!detail && !detailError" role="status">
                            주문 상품 정보를 불러오고 있습니다.
                        </p>
                        <p v-if="detailError" class="payment-result-error" role="status">
                            {{ detailError }}
                        </p>
                        <article
                            v-for="(item, index) in detail?.items || []"
                            :key="item.orderItemId || `${item.productName}-${index}`"
                        >
                            <div class="payment-result-item-image">
                                <img
                                    v-if="itemImageUrl(item, index)"
                                    :src="itemImageUrl(item, index)"
                                    :alt="item.productName"
                                    @error="imageFailed(index)"
                                />
                                <span
                                    v-else
                                    class="c-image-placeholder"
                                    role="img"
                                    aria-label="상품 이미지 없음"
                                    >이미지 없음</span
                                >
                            </div>
                            <div class="payment-result-item-info">
                                <strong>{{ item.productName }}</strong>
                                <p v-if="item.color && item.color !== 'DEFAULT'">
                                    색상 {{ item.color }}
                                </p>
                                <p>사이즈 {{ item.size }} · {{ item.quantity }}개</p>
                            </div>
                            <strong class="payment-result-item-price">{{
                                formatWon(item.totalPrice)
                            }}</strong>
                        </article>
                        <p v-if="!detailError && detail && !detail.items?.length">
                            주문 상품 정보를 표시할 수 없습니다.
                        </p>
                    </section>

                    <section
                        v-if="flow === 'pc' && detail?.recipientName"
                        class="payment-result-shipping"
                        aria-label="배송 정보"
                    >
                        <h2>배송 정보</h2>
                        <p>
                            <strong>{{ detail.recipientName }}</strong>
                            <span v-if="detail.recipientPhone">
                                · {{ maskRecipientPhone(detail.recipientPhone) }}
                            </span>
                        </p>
                        <p>({{ detail.postalCode }}) {{ detail.address }}</p>
                        <p v-if="detail.addressDetail">{{ detail.addressDetail }}</p>
                        <p v-if="detail.deliveryRequest" class="payment-result-delivery-request">
                            배송 요청사항 · {{ detail.deliveryRequest }}
                        </p>
                    </section>
                </div>

                <aside v-if="detail" class="payment-result-total" aria-label="결제 정보">
                    <h2>결제 정보</h2>
                    <dl>
                        <div>
                            <dt>상품 금액</dt>
                            <dd>{{ formatWon(detail.totalProductAmount ?? detail.amount) }}</dd>
                        </div>
                        <div>
                            <dt>배송비</dt>
                            <dd>
                                {{
                                    Number(detail.shippingFee) === 0
                                        ? '무료배송'
                                        : formatWon(detail.shippingFee)
                                }}
                            </dd>
                        </div>
                        <div v-if="detail.paymentMethod">
                            <dt>결제 수단</dt>
                            <dd>{{ detail.paymentMethod }}</dd>
                        </div>
                        <div class="final">
                            <dt>최종 결제 금액</dt>
                            <dd>
                                {{
                                    formatWon(detail.totalAmount ?? detail.amount ?? status?.amount)
                                }}
                            </dd>
                        </div>
                    </dl>
                    <p v-if="status?.paidAt || detail.paidAt">
                        결제 완료 · {{ formatSeoulDate(status?.paidAt || detail.paidAt) }}
                    </p>
                </aside>
                <aside v-else class="payment-result-total" role="status">
                    <h2>결제 정보</h2>
                    <p>{{ detailError || '주문 정보를 불러오고 있습니다.' }}</p>
                </aside>
            </div>

            <div class="payment-result-actions">
                <button class="btn btn-primary" type="button" @click="shopping">
                    계속 쇼핑하기
                </button>
                <button v-if="isPaid() && flow === 'pc'" class="btn" type="button" @click="myPage">
                    마이페이지
                </button>
            </div>
        </template>
    </main>
</template>
