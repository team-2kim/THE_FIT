<script setup>
import QRCode from 'qrcode';
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import {
    formatCountdown,
    formatSeoulDate,
    formatWon,
    isOrderStatusPollingComplete,
    orderStatusMessage,
    remainingSeconds,
} from '../api/order-domain.js';
import { createOrderStatusPoller } from '../order-status-poller.js';
import {
    buildTossPaymentParams,
    canStartDirectPayment,
    cachePaymentQr,
    clearCachedPaymentQr,
    getCachedPaymentQr,
} from '../payment-domain.js';
import { openTossPaymentWindow } from '../toss-payment-window.js';
import PageHead from '../components/PageHead.vue';
import OrderCancelModal from '../components/OrderCancelModal.vue';
import { useShop } from '../store.js';

const route = useRoute();
const router = useRouter();
const shop = useShop();
const clientKey = import.meta.env?.VITE_TOSS_CLIENT_KEY || '';
const order = ref(null);
const status = ref('');
const now = ref(Date.now());
const loading = ref(true);
const error = ref('');
const statusError = ref('');
const qrDataUrl = ref('');
const qrExpiresAt = ref('');
const qrExpired = ref(false);
const qrLoading = ref(false);
const qrError = ref('');
const directPaying = ref(false);
const directError = ref('');
const failedImages = ref([]);
const cancelModalOpen = ref(false);
let requestVersion = 0;
let ticker = null;
let poller = null;

const orderNumber = computed(() => String(route.params.orderNumber || ''));
const remaining = computed(() =>
    order.value?.paymentExpiresAt
        ? remainingSeconds(order.value.paymentExpiresAt, now.value)
        : null,
);
const qrRemaining = computed(() =>
    qrExpiresAt.value ? remainingSeconds(qrExpiresAt.value, now.value) : null,
);
const countdown = computed(() => formatCountdown(remaining.value));
const qrCountdown = computed(() => formatCountdown(qrRemaining.value));
const canDirectPay = computed(
    () =>
        !isMock &&
        canStartDirectPayment({
            orderStatus: status.value,
            secondsRemaining: remaining.value,
            requesting: directPaying.value,
            clientKey,
        }),
);
const canIssueQr = computed(
    () => status.value === 'PENDING_PAYMENT' && remaining.value > 0 && !qrLoading.value,
);
const qrAvailable = computed(
    () => Boolean(qrDataUrl.value) && qrRemaining.value > 0 && status.value === 'PENDING_PAYMENT',
);
const hasExpiredOnClock = computed(
    () => status.value === 'PENDING_PAYMENT' && remaining.value === 0,
);
const statusTitle = computed(() => orderStatusMessage(status.value));

function stopActivity() {
    if (ticker) clearInterval(ticker);
    ticker = null;
    poller?.stop();
    poller = null;
}

function clearQr() {
    qrDataUrl.value = '';
    qrExpiresAt.value = '';
    if (orderNumber.value) clearCachedPaymentQr(orderNumber.value);
}

async function renderQr(paymentUrl) {
    return QRCode.toDataURL(paymentUrl, {
        errorCorrectionLevel: 'M',
        margin: 1,
        width: 256,
    });
}

async function issueQr({ force = false } = {}) {
    if (!canIssueQr.value || isMock) return false;
    qrError.value = '';
    qrExpired.value = false;
    if (!force) {
        const cached = getCachedPaymentQr(orderNumber.value, Date.now());
        if (cached) {
            qrDataUrl.value = cached.dataUrl;
            qrExpiresAt.value = cached.qrExpiresAt;
            return true;
        }
    }

    qrLoading.value = true;
    try {
        const issued = await api.issuePaymentQr(orderNumber.value);
        if (orderNumber.value !== String(route.params.orderNumber || '')) return false;
        if (!issued?.paymentUrl || !issued?.qrExpiresAt) {
            throw new Error('QR 결제 정보를 확인할 수 없습니다.');
        }
        const issuedUrl = new URL(issued.paymentUrl);
        const issuedExpiry = Date.parse(issued.qrExpiresAt);
        if (
            !['https:', 'http:'].includes(issuedUrl.protocol) ||
            !Number.isFinite(issuedExpiry) ||
            issuedExpiry <= Date.now()
        ) {
            throw new Error('QR 결제 링크의 유효시간을 확인할 수 없습니다. 다시 발급해 주세요.');
        }
        const dataUrl = await renderQr(issued.paymentUrl);
        if (orderNumber.value !== String(route.params.orderNumber || '')) return false;
        qrDataUrl.value = dataUrl;
        qrExpiresAt.value = issued.qrExpiresAt;
        cachePaymentQr(orderNumber.value, {
            paymentUrl: issued.paymentUrl,
            qrExpiresAt: issued.qrExpiresAt,
            expiresAt: issuedExpiry,
            dataUrl,
        });
        return true;
    } catch (requestError) {
        if (requestError.status === 401) shop.clear();
        qrError.value =
            requestError.status === 429
                ? 'QR을 자주 발급했습니다. 잠시 후 다시 시도해 주세요.'
                : requestError.status === 409 || requestError.code === 'PAYMENT_ORDER_EXPIRED'
                  ? '주문 결제 시간이 끝나 QR을 발급할 수 없습니다.'
                  : requestError.message || 'QR 코드를 발급하지 못했습니다.';
        return false;
    } finally {
        qrLoading.value = false;
    }
}

async function moveToPaymentComplete(nextOrderNumber) {
    clearQr();
    await router.replace({
        path: '/pay/success',
        query: { orderNumber: nextOrderNumber, flow: 'pc' },
    });
}

async function loadOrder(nextOrderNumber) {
    const version = ++requestVersion;
    stopActivity();
    order.value = null;
    status.value = '';
    statusError.value = '';
    error.value = '';
    qrError.value = '';
    qrExpired.value = false;
    clearQr();
    failedImages.value = [];

    if (isMock) {
        loading.value = false;
        error.value = '실제 주문 조회는 실제 API 모드에서만 사용할 수 있습니다.';
        return;
    }

    loading.value = true;
    try {
        const result = await api.getOrder(nextOrderNumber);
        if (version !== requestVersion || nextOrderNumber !== orderNumber.value) return;
        order.value = result;
        status.value = result.orderStatus;
        now.value = Date.now();
        if (status.value === 'PAID') {
            await moveToPaymentComplete(nextOrderNumber);
            return;
        }

        poller = createOrderStatusPoller({
            fetchStatus: () => api.getOrderStatus(nextOrderNumber),
            onStatus: (latest) => {
                if (version !== requestVersion || nextOrderNumber !== orderNumber.value) return;
                status.value = latest.orderStatus;
                if (latest.paymentExpiresAt) {
                    order.value = { ...order.value, paymentExpiresAt: latest.paymentExpiresAt };
                }
                statusError.value = '';
                if (latest.orderStatus === 'PAID') void moveToPaymentComplete(nextOrderNumber);
            },
            onError: (requestError) => {
                if (requestError.status === 401) {
                    poller?.stop();
                    shop.clear();
                    return;
                }
                if ([403, 404].includes(requestError.status)) {
                    poller?.stop();
                    statusError.value =
                        '주문 상태를 확인할 수 없습니다. 주문번호와 로그인 정보를 확인해 주세요.';
                    return;
                }
                statusError.value =
                    '주문 상태를 잠시 확인할 수 없습니다. 자동으로 다시 확인합니다.';
            },
        });
        if (!isOrderStatusPollingComplete(result.orderStatus)) poller.start();
        if (result.orderStatus === 'PENDING_PAYMENT') void issueQr();
        ticker = setInterval(() => {
            now.value = Date.now();
        }, 1000);
    } catch (requestError) {
        if (version !== requestVersion || nextOrderNumber !== orderNumber.value) return;
        if (requestError.status === 401) shop.clear();
        error.value = requestError.message || '주문 정보를 불러오지 못했습니다.';
    } finally {
        if (version === requestVersion) loading.value = false;
    }
}

watch(
    orderNumber,
    (value) => {
        if (value) void loadOrder(value);
        else {
            requestVersion += 1;
            stopActivity();
            loading.value = false;
            error.value = '주문번호가 없습니다.';
        }
    },
    { immediate: true },
);

watch(qrRemaining, (value) => {
    if (value === 0) {
        qrExpired.value = true;
        clearQr();
    }
});

watch(status, (value) => {
    if (value !== 'PENDING_PAYMENT') clearQr();
});

watch(remaining, (value, previous) => {
    if (value === 0 && previous > 0 && status.value === 'PENDING_PAYMENT') {
        clearQr();
        void poller?.checkNow();
    }
});

function visibilityChanged() {
    now.value = Date.now();
    poller?.onVisibilityChange();
}

if (typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', visibilityChanged);
}

function imageKey(item) {
    return String(item.orderItemId || item.productOptionId);
}

function imageFailed(item) {
    const key = imageKey(item);
    if (!failedImages.value.includes(key)) failedImages.value = [...failedImages.value, key];
}

async function payOnThisDevice() {
    if (!canDirectPay.value || isMock) return;
    directPaying.value = true;
    directError.value = '';
    try {
        const prepared = await api.preparePayment(orderNumber.value);
        const params = buildTossPaymentParams(prepared, {
            flow: 'pc',
            orderNumber: orderNumber.value,
        });
        await openTossPaymentWindow(params, { clientKey });
        directError.value =
            '결제창으로 이동하지 못했습니다. 주문 상태를 확인한 뒤 다시 시도해 주세요.';
    } catch (requestError) {
        if (requestError.status === 401) shop.clear();
        if (requestError.code === 'PAYMENT_ALREADY_PROCESSING') void poller?.checkNow();
        directError.value =
            requestError.code === 'PAYMENT_ORDER_EXPIRED' ||
            requestError.code === 'PAYMENT_ORDER_STATE_CONFLICT'
                ? '주문 결제 시간이 끝났거나 이미 결제가 진행 중입니다. 주문 상태를 다시 확인해 주세요.'
                : requestError.message || '이 기기에서 결제를 시작하지 못했습니다.';
    } finally {
        directPaying.value = false;
    }
}

function retryStatus() {
    statusError.value = '';
    void poller?.checkNow();
}

function backToShopping() {
    void router.push('/products');
}

function expiredDestination() {
    if (order.value?.orderType === 'CART') return '/cart';
    const productId = order.value?.items?.[0]?.productId;
    return productId ? `/products/${productId}` : '/products';
}

async function onCancellationUpdated(result) {
    cancelModalOpen.value = false;
    await router.replace(`/mypage/orders/${encodeURIComponent(result.orderNumber)}`);
}

onBeforeUnmount(() => {
    requestVersion += 1;
    stopActivity();
    if (typeof document !== 'undefined') {
        document.removeEventListener('visibilitychange', visibilityChanged);
    }
});
</script>

<template>
    <div class="payment-pending-page">
        <PageHead
            eyebrow="ORDER STATUS"
            title="주문 확인"
            subtitle="서버에서 주문 상태를 확인합니다."
        />

        <div v-if="loading" class="loading" role="status" aria-busy="true">
            <span class="spinner"></span>
            <p>주문 정보를 불러오는 중입니다.</p>
        </div>
        <section v-else-if="error" class="empty-state" role="alert">
            <h2>주문 정보를 확인할 수 없습니다.</h2>
            <p>{{ error }}</p>
            <div class="button-row">
                <button class="btn" type="button" @click="loadOrder(orderNumber)">다시 시도</button>
                <button class="btn btn-primary" type="button" @click="backToShopping">
                    쇼핑 계속하기
                </button>
            </div>
        </section>
        <template v-else-if="order">
            <section
                class="payment-status-banner"
                :class="`is-${status.toLowerCase()}`"
                aria-live="polite"
            >
                <p class="eyebrow">
                    {{ status === 'PENDING_PAYMENT' ? 'ORDER RECEIVED' : 'ORDER STATUS' }}
                </p>
                <h2>{{ statusTitle }}</h2>
                <p v-if="status === 'PENDING_PAYMENT'">
                    주문이 접수되었습니다. 결제 대기 시간 안에 결제를 완료해 주세요.
                </p>
                <p v-else-if="status === 'PAYMENT_PROCESSING'">
                    결제 결과를 확인하고 있습니다. 새 결제를 시작하지 말고 잠시 기다려 주세요.
                </p>
                <p v-else-if="status === 'EXPIRED'">
                    확보된 상품 재고가 해제되었습니다. 다시 주문하려면 상품 정보를 확인해 주세요.
                </p>
                <p v-if="statusError" class="payment-status-error" role="status">
                    {{ statusError }}
                </p>
                <button v-if="statusError" class="text-button" type="button" @click="retryStatus">
                    상태 다시 확인
                </button>
                <div
                    v-if="['PENDING_PAYMENT', 'PAYMENT_PROCESSING'].includes(status)"
                    class="payment-countdown"
                    role="timer"
                    aria-live="off"
                >
                    <span>남은 결제 시간</span>
                    <strong>{{ countdown }}</strong>
                    <small v-if="hasExpiredOnClock"
                        >결제 시간이 종료되어 주문 상태를 확인하고 있습니다.</small
                    >
                </div>
            </section>

            <div class="payment-order-layout">
                <section class="order-checkout-section">
                    <div class="checkout-section-heading">
                        <h2>주문 상품</h2>
                        <span>주문번호 {{ order.orderNumber }}</span>
                    </div>
                    <article
                        v-for="item in order.items"
                        :key="item.orderItemId"
                        class="checkout-order-item"
                    >
                        <div class="checkout-order-image">
                            <img
                                v-if="item.imageUrl && !failedImages.includes(imageKey(item))"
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
                    </article>
                </section>

                <aside class="payment-order-summary">
                    <h2>배송 정보</h2>
                    <p>
                        <strong>{{ order.recipientName }}</strong> · {{ order.recipientPhone }}
                    </p>
                    <p>({{ order.postalCode }}) {{ order.address }}</p>
                    <p v-if="order.addressDetail">{{ order.addressDetail }}</p>
                    <p v-if="order.deliveryRequest" class="payment-delivery-request">
                        요청사항 · {{ order.deliveryRequest }}
                    </p>
                    <dl class="payment-order-totals">
                        <div>
                            <dt>상품 금액</dt>
                            <dd>{{ formatWon(order.totalProductAmount) }}</dd>
                        </div>
                        <div>
                            <dt>배송비</dt>
                            <dd>
                                {{
                                    Number(order.shippingFee) === 0
                                        ? '무료배송'
                                        : formatWon(order.shippingFee)
                                }}
                            </dd>
                        </div>
                        <div class="final">
                            <dt>최종 결제 금액</dt>
                            <dd>{{ formatWon(order.totalAmount) }}</dd>
                        </div>
                    </dl>
                    <p class="payment-order-date">
                        주문 일시 · {{ formatSeoulDate(order.createdAt) }}
                    </p>
                    <p v-if="order.paidAt">결제 확인 일시 · {{ formatSeoulDate(order.paidAt) }}</p>
                    <p v-if="order.paymentExpiresAt">
                        결제 만료 예정 · {{ formatSeoulDate(order.paymentExpiresAt) }}
                    </p>
                </aside>
            </div>

            <section v-if="status === 'PENDING_PAYMENT'" class="payment-qr-section">
                <div>
                    <p class="eyebrow">TEST PAYMENT</p>
                    <h2>휴대폰으로 QR 코드를 스캔해 결제하세요.</h2>
                    <p>테스트 결제입니다. 실제 금액이 청구되지 않습니다.</p>
                </div>
                <div v-if="qrAvailable" class="payment-qr-code">
                    <img :src="qrDataUrl" alt="휴대폰에서 열 테스트 결제 QR 코드" />
                    <p>
                        QR 유효시간 <strong>{{ qrCountdown }}</strong>
                    </p>
                </div>
                <div v-else class="payment-qr-unavailable" role="status">
                    <span v-if="qrLoading" class="spinner" aria-hidden="true"></span>
                    <p v-if="qrLoading">QR 코드를 준비하고 있습니다.</p>
                    <p v-else-if="remaining === 0">
                        주문 결제 시간이 끝나 QR을 발급할 수 없습니다.
                    </p>
                    <p v-else-if="qrExpired">QR이 만료되었습니다. 새 QR을 발급해 주세요.</p>
                    <p v-else-if="qrError">{{ qrError }}</p>
                    <p v-else>QR 코드를 발급해 결제를 시작해 주세요.</p>
                </div>
                <div class="payment-qr-actions">
                    <button
                        class="btn btn-primary"
                        type="button"
                        :disabled="!canIssueQr"
                        @click="issueQr({ force: true })"
                    >
                        {{
                            qrLoading
                                ? '처리 중…'
                                : qrAvailable || qrExpired
                                  ? 'QR 다시 발급'
                                  : 'QR 발급'
                        }}
                    </button>
                    <button
                        class="btn"
                        type="button"
                        :disabled="!canDirectPay"
                        @click="payOnThisDevice"
                    >
                        {{
                            directPaying ? '결제 정보를 준비하고 있습니다.' : '이 기기에서 결제하기'
                        }}
                    </button>
                </div>
                <p v-if="qrError" class="payment-status-error" role="alert">{{ qrError }}</p>
                <p v-if="directError" class="payment-status-error" role="alert">
                    {{ directError }}
                </p>
                <p
                    v-if="!clientKey.startsWith('test_ck_')"
                    class="payment-status-error"
                    role="status"
                >
                    테스트 결제 설정이 없어 직접 결제를 시작할 수 없습니다.
                </p>
            </section>

            <section
                v-else-if="status === 'PAYMENT_PROCESSING'"
                class="payment-integration-placeholder"
                role="status"
            >
                <p class="eyebrow">PAYMENT CHECK</p>
                <h2>결제 결과 확인 중</h2>
                <p>
                    서버가 결제 결과를 확인하고 있습니다. 이 단계에서는 새 결제를 시작하지 않습니다.
                </p>
            </section>

            <div class="payment-pending-actions">
                <button
                    v-if="order.cancelable && status === 'PENDING_PAYMENT'"
                    class="btn"
                    type="button"
                    @click="cancelModalOpen = true"
                >
                    주문 취소
                </button>
                <RouterLink
                    v-if="status === 'EXPIRED'"
                    class="btn btn-primary"
                    :to="expiredDestination()"
                >
                    {{ order.orderType === 'CART' ? '장바구니로 돌아가기' : '상품 확인하기' }}
                </RouterLink>
                <button class="btn" type="button" @click="backToShopping">쇼핑 계속하기</button>
            </div>
        </template>
        <OrderCancelModal
            :show="cancelModalOpen"
            :order="order"
            @close="cancelModalOpen = false"
            @updated="onCancellationUpdated"
        />
    </div>
</template>
