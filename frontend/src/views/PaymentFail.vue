<script setup>
import { computed, onBeforeUnmount, ref } from 'vue';
import { useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import {
    formatCountdown,
    formatWon,
    isOrderStatusPollingComplete,
    remainingSeconds,
} from '../api/order-domain.js';
import { createOrderStatusPoller } from '../order-status-poller.js';
import {
    buildTossPaymentParams,
    cleanPaymentRedirectUrl,
    parsePaymentContext,
    parseTossFailureCode,
    paymentFailureMessage,
} from '../payment-domain.js';
import { openTossPaymentWindow } from '../toss-payment-window.js';

const router = useRouter();
const clientKey = import.meta.env?.VITE_TOSS_CLIENT_KEY || '';
const context =
    typeof window === 'undefined'
        ? { flow: 'mobile', orderNumber: null }
        : parsePaymentContext(window.location.search);
const failureCode =
    typeof window === 'undefined' ? null : parseTossFailureCode(window.location.search);
const flow = context.flow;
const orderNumber = ref(context.orderNumber || '');
const status = ref(null);
const loading = ref(true);
const retrying = ref(false);
const error = ref('');
const now = ref(Date.now());
let poller = null;
let ticker = null;
let generation = 0;

if (typeof window !== 'undefined') {
    cleanPaymentRedirectUrl(window.location, window.history, '/pay/fail', context);
}

const remaining = computed(() => remainingSeconds(status.value?.paymentExpiresAt, now.value));
const canRetry = computed(
    () =>
        !isMock &&
        clientKey.startsWith('test_ck_') &&
        status.value?.orderStatus === 'PENDING_PAYMENT' &&
        remaining.value > 0 &&
        [null, undefined, 'READY'].includes(status.value?.paymentStatus) &&
        !retrying.value &&
        !loading.value,
);

function stopActivity() {
    poller?.stop();
    poller = null;
    if (ticker) clearInterval(ticker);
    ticker = null;
}

async function readStatus(version) {
    const latest =
        flow === 'pc' && orderNumber.value
            ? await api.getOrderStatus(orderNumber.value)
            : await api.getMobilePaymentStatus();
    if (
        flow === 'mobile' &&
        context.orderNumber &&
        latest?.orderNumber &&
        latest.orderNumber !== context.orderNumber
    ) {
        throw Object.assign(new Error('QR 주문과 모바일 세션이 일치하지 않습니다.'), {
            status: 403,
            code: 'PAYMENT_SESSION_ORDER_MISMATCH',
        });
    }
    if (version === generation) status.value = latest;
    return latest;
}

function startPolling(version) {
    poller?.stop();
    poller = createOrderStatusPoller({
        fetchStatus: () => readStatus(version),
        onStatus: (latest) => {
            if (version === generation) status.value = latest;
        },
        onError: () => {
            if (version === generation) error.value = '주문 상태를 잠시 확인할 수 없습니다.';
        },
    });
    if (!isOrderStatusPollingComplete(status.value?.orderStatus))
        poller.start({ immediate: false });
}

async function initialize() {
    const version = ++generation;
    stopActivity();
    loading.value = true;
    error.value = '';
    if (isMock) {
        error.value = '실제 결제 상태는 실제 API 모드에서만 확인할 수 있습니다.';
        loading.value = false;
        return;
    }
    try {
        const latest = await readStatus(version);
        if (version !== generation) return;
        if (latest?.orderStatus === 'PAID') {
            await router.replace({
                path: '/pay/success',
                query: { orderNumber: orderNumber.value, flow },
            });
            return;
        }
        if (!isOrderStatusPollingComplete(latest?.orderStatus)) startPolling(version);
        ticker = setInterval(() => {
            now.value = Date.now();
        }, 1000);
    } catch (requestError) {
        if (version === generation) {
            error.value =
                requestError.status === 401
                    ? '모바일 결제 세션이 만료되었습니다. PC에서 결제 화면을 다시 열어 주세요.'
                    : requestError.code === 'PAYMENT_SESSION_ORDER_MISMATCH'
                      ? 'QR 결제 주문과 모바일 세션이 일치하지 않아 주문을 표시하지 않았습니다.'
                      : '주문 상태를 확인하지 못했습니다. 서버 확인 전에는 새 결제를 시작할 수 없습니다.';
        }
    } finally {
        if (version === generation) loading.value = false;
    }
}

async function retryPayment() {
    if (!canRetry.value) return;
    retrying.value = true;
    error.value = '';
    try {
        const prepared = await api.preparePayment(flow === 'pc' ? orderNumber.value : undefined, {
            mobileSession: flow !== 'pc',
        });
        const params = buildTossPaymentParams(prepared, { flow, orderNumber: orderNumber.value });
        await openTossPaymentWindow(params);
        error.value = '결제창을 열지 못했습니다. 서버 주문 상태를 확인해 주세요.';
        await initialize();
    } catch (requestError) {
        error.value = requestError.message || '결제를 다시 시작하지 못했습니다.';
        if (requestError.code === 'PAYMENT_ALREADY_PROCESSING') void poller?.checkNow();
    } finally {
        retrying.value = false;
    }
}

function retryStatus() {
    error.value = '';
    if (poller) void poller.checkNow();
    else void initialize();
}

function backToOrder() {
    if (status.value?.orderStatus === 'PENDING_PAYMENT' && flow === 'pc' && orderNumber.value) {
        void router.replace(`/payment/pending/${encodeURIComponent(orderNumber.value)}`);
    } else {
        void router.replace('/products');
    }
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
    <main class="payment-result-page is-compact" aria-live="polite">
        <a class="payment-result-logo" href="/" aria-label="THE FIT 홈">THE FIT<span>.</span></a>
        <div v-if="loading" class="payment-result-state" role="status" aria-busy="true">
            <span class="spinner"></span>
            <p>주문 상태를 확인하고 있습니다.</p>
        </div>
        <template v-else>
            <section class="payment-result-state is-failure">
                <p class="eyebrow">PAYMENT NOT COMPLETED</p>
                <h1>
                    {{
                        status?.orderStatus === 'PAID'
                            ? '결제가 완료되었습니다.'
                            : '결제가 완료되지 않았습니다.'
                    }}
                </h1>
                <p>
                    {{
                        status?.orderStatus === 'PAID'
                            ? '서버에서 결제 완료 상태를 확인했습니다.'
                            : paymentFailureMessage(failureCode)
                    }}
                </p>
                <p v-if="status?.orderStatus === 'PAYMENT_PROCESSING'">
                    결제 승인 결과를 확인 중입니다. 새 결제를 시작하지 마세요.
                </p>
                <p v-if="status?.orderStatus === 'EXPIRED'">
                    결제 시간이 만료되어 확보된 재고가 해제되었습니다.
                </p>
                <p v-if="status?.orderStatus === 'PENDING_PAYMENT' && remaining > 0">
                    주문은 결제 대기 상태이며 {{ formatCountdown(remaining) }} 동안 유효합니다.
                </p>
                <p v-if="orderNumber" class="payment-result-order-number">
                    주문번호 {{ orderNumber }}
                </p>
                <p v-if="error" class="payment-result-error" role="alert">{{ error }}</p>
                <button v-if="error" class="btn" type="button" @click="retryStatus">
                    상태 다시 확인
                </button>
            </section>
            <div class="payment-result-actions">
                <button
                    v-if="canRetry"
                    class="btn btn-primary"
                    type="button"
                    :disabled="retrying"
                    @click="retryPayment"
                >
                    {{ retrying ? '결제 정보를 준비하고 있습니다.' : '결제 다시 시도' }}
                </button>
                <button class="btn" type="button" @click="backToOrder">
                    {{
                        flow === 'pc' && status?.orderStatus === 'PENDING_PAYMENT'
                            ? '주문 화면으로 돌아가기'
                            : '쇼핑 계속하기'
                    }}
                </button>
            </div>
        </template>
    </main>
</template>
