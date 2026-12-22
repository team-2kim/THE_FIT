<script setup>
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
import PageHead from '../components/PageHead.vue';
import { useShop } from '../store.js';

const route = useRoute();
const router = useRouter();
const shop = useShop();
const order = ref(null);
const status = ref('');
const now = ref(Date.now());
const loading = ref(true);
const error = ref('');
const statusError = ref('');
const failedImages = ref([]);
let requestVersion = 0;
let ticker = null;
let poller = null;

const orderNumber = computed(() => String(route.params.orderNumber || ''));
const remaining = computed(() =>
    order.value?.paymentExpiresAt
        ? remainingSeconds(order.value.paymentExpiresAt, now.value)
        : null,
);
const countdown = computed(() => formatCountdown(remaining.value));
const isWaiting = computed(() => ['PENDING_PAYMENT', 'PAYMENT_PROCESSING'].includes(status.value));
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

async function loadOrder(nextOrderNumber) {
    const version = ++requestVersion;
    stopActivity();
    order.value = null;
    status.value = '';
    statusError.value = '';
    error.value = '';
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

        poller = createOrderStatusPoller({
            fetchStatus: () => api.getOrderStatus(nextOrderNumber),
            onStatus: (latest) => {
                if (version !== requestVersion || nextOrderNumber !== orderNumber.value) return;
                status.value = latest.orderStatus;
                statusError.value = '';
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

watch(remaining, (value, previous) => {
    if (value === 0 && previous > 0 && status.value === 'PENDING_PAYMENT') {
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
                    주문이 접수되었습니다. 결제 연동은 준비 중입니다.
                </p>
                <p v-else-if="status === 'PAYMENT_PROCESSING'">
                    결제 결과를 서버에서 확인하고 있습니다.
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
                    v-if="status === 'PENDING_PAYMENT'"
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

            <section class="payment-integration-placeholder">
                <p class="eyebrow">PAYMENT</p>
                <h2>결제 수단 준비 중</h2>
                <p>
                    실제 결제 및 QR 결제는 아직 연결되지 않았습니다. 결제 상태는 서버 응답으로만
                    갱신됩니다.
                </p>
            </section>

            <div class="payment-pending-actions">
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
    </div>
</template>
