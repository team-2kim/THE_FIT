<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { api, isMock } from '../api/index.js';
import {
    formatCountdown,
    formatSeoulDate,
    formatWon,
    isOrderStatusPollingComplete,
    remainingSeconds,
} from '../api/order-domain.js';
import { createOrderStatusPoller } from '../order-status-poller.js';
import {
    buildTossPaymentParams,
    hasConfirmedMobilePaymentSession,
    markMobilePaymentSessionConfirmed,
    mobilePaymentAmounts,
    paymentItemImageUrl,
    parsePaymentContext,
    parseQrTokenHash,
    paymentStatusMessage,
} from '../payment-domain.js';
import { openTossPaymentWindow } from '../toss-payment-window.js';

const clientKey = import.meta.env?.VITE_TOSS_CLIENT_KEY || '';
const sdkConfigured = clientKey.startsWith('test_ck_');
const payment = ref(null);
const status = ref(null);
const now = ref(Date.now());
const loading = ref(true);
const exchanging = ref(false);
const paying = ref(false);
const errorTitle = ref('');
const errorMessage = ref('');
const statusError = ref('');
let pendingToken = null;
const expectedOrderNumber = ref(
    typeof window === 'undefined' ? null : parsePaymentContext(window.location.search).orderNumber,
);
let requestVersion = 0;
let ticker = null;
let poller = null;

const remaining = computed(() =>
    payment.value?.paymentExpiresAt
        ? remainingSeconds(payment.value.paymentExpiresAt, now.value)
        : null,
);
const countdown = computed(() => formatCountdown(remaining.value));
const amounts = computed(() => mobilePaymentAmounts(payment.value));
const shippingFee = computed(() => amounts.value.shippingFee);
const failedImageIndexes = ref([]);
const canPay = computed(
    () =>
        !isMock &&
        sdkConfigured &&
        status.value?.orderStatus === 'PENDING_PAYMENT' &&
        remaining.value > 0 &&
        shippingFee.value !== null &&
        amounts.value.totalAmount !== null &&
        !loading.value &&
        !exchanging.value &&
        !paying.value,
);
const isCompleted = computed(() => status.value?.orderStatus === 'PAID');
const isExpired = computed(
    () =>
        status.value?.orderStatus === 'EXPIRED' ||
        (status.value?.orderStatus === 'PENDING_PAYMENT' && remaining.value === 0),
);
const statusLabel = computed(() =>
    status.value
        ? paymentStatusMessage(status.value.orderStatus, status.value.paymentStatus)
        : '주문 상태를 확인하고 있습니다.',
);

function stopPoller() {
    poller?.stop();
    poller = null;
}

function stopActivity() {
    stopPoller();
    if (ticker) clearInterval(ticker);
    ticker = null;
}

function showQrError(code) {
    if (code === 'PAYMENT_QR_EXPIRED' || code === 'PAYMENT_ORDER_EXPIRED') {
        errorTitle.value = 'QR 또는 주문 시간이 만료되었습니다.';
        errorMessage.value = 'PC에서 결제 대기 화면을 열고 새 QR을 발급해 주세요.';
    } else if (code === 'PAYMENT_QR_INVALID') {
        errorTitle.value = '이미 사용했거나 유효하지 않은 QR입니다.';
        errorMessage.value = '결제 대기 화면에서 새 QR을 발급해 다시 스캔해 주세요.';
    } else if (code === 'PAYMENT_SESSION_INVALID') {
        errorTitle.value = '모바일 결제 세션이 만료되었습니다.';
        errorMessage.value = 'PC 결제 화면에서 새 QR을 발급해 다시 스캔해 주세요.';
    } else if (code === 'NETWORK_ERROR' || code === 'HTTP_ERROR' || !code) {
        errorTitle.value = 'QR 확인이 잠시 지연되고 있습니다.';
        errorMessage.value = '같은 QR 토큰으로 다시 확인하거나 PC에서 새 QR을 발급해 주세요.';
    } else {
        errorTitle.value = 'QR 결제를 시작할 수 없습니다.';
        errorMessage.value = '주문 상태를 확인한 뒤 다시 시도해 주세요.';
    }
}

async function fetchMobileStatus(version = requestVersion) {
    const latest = await api.getMobilePaymentStatus();
    if (version !== requestVersion) return latest;
    status.value = latest;
    statusError.value = '';
    return latest;
}

function startStatusPolling(version) {
    stopPoller();
    poller = createOrderStatusPoller({
        fetchStatus: () => api.getMobilePaymentStatus(),
        onStatus: (latest) => {
            if (version !== requestVersion) return;
            status.value = latest;
            statusError.value = '';
        },
        onError: (requestError) => {
            if (version !== requestVersion) return;
            statusError.value =
                requestError.status === 401
                    ? '모바일 결제 세션이 만료되었습니다. QR을 다시 스캔해 주세요.'
                    : '결제 상태를 확인할 수 없습니다. 잠시 후 다시 확인합니다.';
            if (requestError.status === 401) stopPoller();
        },
    });
    if (!isOrderStatusPollingComplete(status.value?.orderStatus))
        poller.start({ immediate: false });
}

async function loadMobileOrder({ exchange = false } = {}) {
    const version = ++requestVersion;
    stopActivity();
    payment.value = null;
    status.value = null;
    statusError.value = '';
    errorTitle.value = '';
    errorMessage.value = '';
    loading.value = true;

    if (isMock) {
        loading.value = false;
        errorTitle.value = '모바일 결제는 실제 API 모드에서만 사용할 수 있습니다.';
        errorMessage.value = '현재 개발 Mock 화면에는 실제 주문 및 결제 요청을 보내지 않습니다.';
        return;
    }

    try {
        if (exchange) {
            if (!pendingToken) throw new Error('QR 토큰이 없습니다.');
            exchanging.value = true;
            const exchanged = await api.exchangePaymentQr(pendingToken);
            expectedOrderNumber.value = exchanged?.orderNumber || null;
            markMobilePaymentSessionConfirmed(true);
            pendingToken = null;
            exchanging.value = false;
        } else if (!hasConfirmedMobilePaymentSession()) {
            throw Object.assign(new Error('모바일 세션을 확인할 수 없습니다.'), {
                status: 401,
                code: 'PAYMENT_SESSION_INVALID',
            });
        }
        const result = await api.getMobilePayment();
        if (version !== requestVersion) return;
        if (expectedOrderNumber.value && result?.orderNumber !== expectedOrderNumber.value) {
            markMobilePaymentSessionConfirmed(false);
            throw Object.assign(
                new Error('QR로 연 주문과 모바일 세션의 주문이 일치하지 않습니다.'),
                {
                    status: 401,
                    code: 'PAYMENT_SESSION_INVALID',
                },
            );
        }
        payment.value = result;
        failedImageIndexes.value = [];
        status.value = await fetchMobileStatus(version);
        if (version !== requestVersion) return;
        startStatusPolling(version);
        ticker = setInterval(() => {
            now.value = Date.now();
        }, 1000);
    } catch (requestError) {
        if (version !== requestVersion) return;
        if (exchange) {
            if (requestError.status === 400 || requestError.status === 410) pendingToken = null;
            showQrError(requestError.code);
        } else if (requestError.status === 401 || requestError.code === 'PAYMENT_SESSION_INVALID') {
            markMobilePaymentSessionConfirmed(false);
            errorTitle.value = '모바일 결제 세션이 만료되었습니다.';
            errorMessage.value = 'PC 결제 화면에서 QR 코드를 다시 스캔해 주세요.';
        } else {
            errorTitle.value = '주문 정보를 불러오지 못했습니다.';
            errorMessage.value = requestError.message || '네트워크를 확인한 뒤 다시 시도해 주세요.';
        }
    } finally {
        if (version === requestVersion) {
            exchanging.value = false;
            loading.value = false;
        }
    }
}

function retry() {
    if (pendingToken) void loadMobileOrder({ exchange: true });
    else void loadMobileOrder();
}

function imageFailed(index) {
    if (!failedImageIndexes.value.includes(index)) {
        failedImageIndexes.value = [...failedImageIndexes.value, index];
    }
}

function itemImageUrl(item, index) {
    return paymentItemImageUrl(item, failedImageIndexes.value.includes(index));
}

async function startPayment() {
    if (!canPay.value) return;
    paying.value = true;
    errorMessage.value = '';
    try {
        const prepared = await api.preparePayment(undefined, { mobileSession: true });
        const params = buildTossPaymentParams(prepared, {
            flow: 'mobile',
            orderNumber: payment.value.orderNumber,
        });
        await openTossPaymentWindow(params, { clientKey });
        statusError.value = '결제창을 열지 못했습니다. 주문 상태를 확인한 뒤 다시 시도해 주세요.';
    } catch (requestError) {
        if (requestError.code === 'PAYMENT_ALREADY_PROCESSING') {
            statusError.value =
                '결제 결과를 확인 중입니다. 새 결제를 시작하지 말고 잠시 기다려 주세요.';
            void poller?.checkNow();
        } else if (requestError.code === 'PAYMENT_ORDER_EXPIRED') {
            statusError.value = '주문 결제 시간이 만료되었습니다.';
            void poller?.checkNow();
        } else {
            statusError.value = requestError.message || '결제창을 열지 못했습니다.';
        }
    } finally {
        paying.value = false;
    }
}

function visibilityChanged() {
    now.value = Date.now();
    poller?.onVisibilityChange();
}

if (typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', visibilityChanged);
}

watch(remaining, (value, previous) => {
    if (value === 0 && previous > 0) void poller?.checkNow();
});

function initialize() {
    if (typeof window === 'undefined') {
        loading.value = false;
        errorTitle.value = '결제 화면을 열 수 없습니다.';
        return;
    }
    const parsed = parseQrTokenHash(window.location.hash);
    if (window.location.hash) {
        window.history.replaceState(
            window.history.state,
            '',
            `${window.location.pathname}${window.location.search}`,
        );
    }
    if (parsed.status === 'invalid') {
        markMobilePaymentSessionConfirmed(false);
        pendingToken = null;
        loading.value = false;
        showQrError('PAYMENT_QR_INVALID');
        return;
    }
    if (parsed.status === 'valid') {
        markMobilePaymentSessionConfirmed(false);
        pendingToken = parsed.token;
        void loadMobileOrder({ exchange: true });
        return;
    }
    void loadMobileOrder();
}

initialize();

onBeforeUnmount(() => {
    requestVersion += 1;
    stopActivity();
    if (typeof document !== 'undefined') {
        document.removeEventListener('visibilitychange', visibilityChanged);
    }
});
</script>

<template>
    <div class="mobile-payment-page">
        <a class="mobile-payment-logo" href="/" aria-label="THE FIT 홈">THE FIT<span>.</span></a>
        <p class="mobile-payment-badge">토스페이먼츠 테스트 결제</p>

        <div v-if="loading" class="mobile-payment-loading" role="status" aria-busy="true">
            <span class="spinner"></span>
            <p>
                {{ exchanging ? 'QR 결제를 확인하고 있습니다.' : '주문 정보를 불러오고 있습니다.' }}
            </p>
        </div>

        <section v-else-if="errorTitle" class="mobile-payment-state" role="alert">
            <h1>{{ errorTitle }}</h1>
            <p>{{ errorMessage }}</p>
            <button
                v-if="
                    pendingToken ||
                    hasConfirmedMobilePaymentSession() ||
                    errorTitle.includes('주문 정보를')
                "
                class="btn btn-primary"
                type="button"
                @click="retry"
            >
                다시 확인
            </button>
        </section>

        <template v-else-if="payment">
            <section
                class="mobile-payment-state"
                :class="{ 'is-success': isCompleted, 'is-expired': isExpired }"
                aria-live="polite"
            >
                <p class="eyebrow">{{ isCompleted ? 'PAYMENT COMPLETE' : 'ORDER PAYMENT' }}</p>
                <h1>{{ statusLabel }}</h1>
                <p v-if="status?.orderStatus === 'PAYMENT_PROCESSING'">
                    결제 결과를 확인하고 있습니다. 결과가 확정되기 전에는 다시 결제하지 마세요.
                </p>
                <p v-else-if="isExpired">주문이 만료되어 결제를 진행할 수 없습니다.</p>
                <p v-else-if="isCompleted">주문이 결제 완료 상태로 확인되었습니다.</p>
                <p v-if="isCompleted && (status?.paidAt || payment.paidAt)">
                    결제 완료 · {{ formatSeoulDate(status?.paidAt || payment.paidAt) }}
                </p>
                <div
                    v-if="['PENDING_PAYMENT', 'PAYMENT_PROCESSING'].includes(status?.orderStatus)"
                    class="mobile-payment-countdown"
                    role="timer"
                    aria-live="off"
                >
                    <span>결제 남은 시간</span>
                    <strong>{{ countdown }}</strong>
                </div>
                <p v-if="statusError" class="mobile-payment-error" role="status">
                    {{ statusError }}
                </p>
                <button
                    v-if="statusError"
                    class="text-button"
                    type="button"
                    @click="poller?.checkNow()"
                >
                    상태 다시 확인
                </button>
            </section>

            <section class="mobile-payment-order" aria-label="주문 상품">
                <h2>주문 상품</h2>
                <article
                    v-for="(item, index) in payment.items"
                    :key="`${item.productName}-${item.size}-${index}`"
                    class="mobile-payment-item"
                >
                    <div class="mobile-payment-item-image">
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
                    <div class="mobile-payment-item-info">
                        <strong>{{ item.productName }}</strong>
                        <span v-if="item.color && item.color !== 'DEFAULT'">{{ item.color }}</span>
                        <span>사이즈 {{ item.size }} · {{ item.quantity }}개</span>
                    </div>
                    <strong class="mobile-payment-item-price">{{
                        formatWon(item.totalPrice)
                    }}</strong>
                </article>
            </section>

            <section class="mobile-payment-total">
                <dl>
                    <div>
                        <dt>상품 금액</dt>
                        <dd>
                            {{
                                amounts.totalProductAmount === null
                                    ? '확인 중'
                                    : formatWon(amounts.totalProductAmount)
                            }}
                        </dd>
                    </div>
                    <div>
                        <dt>배송비</dt>
                        <dd>
                            {{
                                shippingFee === 0
                                    ? '무료배송'
                                    : shippingFee === null
                                      ? '확인 중'
                                      : formatWon(shippingFee)
                            }}
                        </dd>
                    </div>
                    <div class="final">
                        <dt>최종 결제 금액</dt>
                        <dd>
                            {{
                                amounts.totalAmount === null
                                    ? '확인 중'
                                    : formatWon(amounts.totalAmount)
                            }}
                        </dd>
                    </div>
                </dl>
                <p>주문번호 {{ payment.orderNumber }}</p>
            </section>

            <div class="mobile-payment-actions">
                <button
                    class="btn btn-primary mobile-payment-submit"
                    type="button"
                    :disabled="!canPay"
                    @click="startPayment"
                >
                    {{
                        paying
                            ? '결제 정보를 준비하고 있습니다.'
                            : isCompleted
                              ? '결제 완료'
                              : status?.orderStatus === 'PAYMENT_PROCESSING'
                                ? '결제 결과 확인 중'
                                : amounts.totalAmount === null
                                  ? '결제 금액 확인 중'
                                  : `${formatWon(amounts.totalAmount)} 결제하기`
                    }}
                </button>
                <p v-if="!sdkConfigured" class="mobile-payment-error" role="status">
                    테스트 결제 설정이 없어 결제를 시작할 수 없습니다.
                </p>
                <p v-if="shippingFee === null" class="mobile-payment-error" role="status">
                    주문 금액을 확인할 수 없어 결제를 시작할 수 없습니다. PC에서 주문 상태를 확인해
                    주세요.
                </p>
                <p class="mobile-payment-footnote">테스트 결제는 실제 청구가 발생하지 않습니다.</p>
                <p v-if="isCompleted" class="mobile-payment-footnote">
                    PC에서도 결제 결과를 확인할 수 있습니다.
                </p>
            </div>
        </template>
    </div>
</template>
