<script setup>
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import AccountLayout from '../components/AccountLayout.vue';
import ActionModal from '../components/ActionModal.vue';
import PageHead from '../components/PageHead.vue';
import OrderCancelModal from '../components/OrderCancelModal.vue';
import { getOrder, getOrderDelivery, getOrders } from '../api/order.js';
import {
    formatOrderDate,
    formatOrderWon,
    deliverySteps,
    orderStatusLabel,
    paymentStatusLabel,
    maskPhone,
} from '../api/order-history-domain.js';
import { cancellationStatusLabel } from '../api/order-cancellation-domain.js';

const route = useRoute();
const router = useRouter();
const detail = ref(null);
const delivery = ref(null);
const response = ref(null);
const loading = ref(false);
const error = ref('');
const page = ref(1);
const size = 10;
const status = ref('');
const range = ref('3m');
const startDate = ref('');
const endDate = ref('');
const cancelTarget = ref(null);
const cancellationCompleted = ref(false);
let requestVersion = 0;

const orderNumber = computed(() => route.params.orderNumber || '');
const historyItems = computed(() => response.value?.items || []);
const totalElements = computed(() => response.value?.totalElements || 0);
const pages = computed(() => response.value?.totalPages || 0);
const steps = computed(() => deliverySteps(detail.value));
const dateRange = computed(() => {
    if (range.value === 'all') return { startDate: undefined, endDate: undefined };
    if (range.value === 'custom') {
        return { startDate: startDate.value || undefined, endDate: endDate.value || undefined };
    }
    const months = Number(range.value.replace('m', ''));
    const nowParts = new Intl.DateTimeFormat('en-US', {
        timeZone: 'Asia/Seoul',
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
    })
        .formatToParts(new Date())
        .reduce((values, item) => ({ ...values, [item.type]: item.value }), {});
    const end = `${nowParts.year}-${nowParts.month}-${nowParts.day}`;
    const start = new Date(
        Date.UTC(Number(nowParts.year), Number(nowParts.month) - 1 - months, Number(nowParts.day)),
    )
        .toISOString()
        .slice(0, 10);
    return {
        startDate: start,
        endDate: end,
    };
});

watch(
    () => [
        orderNumber.value,
        page.value,
        status.value,
        range.value,
        startDate.value,
        endDate.value,
    ],
    () => void load(),
    { immediate: true },
);

async function load() {
    const version = ++requestVersion;
    loading.value = true;
    error.value = '';
    if (orderNumber.value) {
        detail.value = null;
        delivery.value = null;
        try {
            const [order, shipping] = await Promise.all([
                getOrder(orderNumber.value),
                getOrderDelivery(orderNumber.value).catch((requestError) => {
                    if (requestError.status === 404 && requestError.code === 'DELIVERY_NOT_FOUND')
                        return null;
                    throw requestError;
                }),
            ]);
            if (version !== requestVersion) return;
            detail.value = order;
            delivery.value = shipping;
        } catch (requestError) {
            if (version === requestVersion)
                error.value = requestError.message || '주문 정보를 불러오지 못했습니다.';
        } finally {
            if (version === requestVersion) loading.value = false;
        }
        return;
    }

    try {
        const dates = dateRange.value;
        const result = await getOrders({
            page: page.value,
            size,
            status: status.value || undefined,
            ...dates,
        });
        if (version === requestVersion) response.value = result;
    } catch (requestError) {
        if (version === requestVersion)
            error.value = requestError.message || '주문내역을 불러오지 못했습니다.';
    } finally {
        if (version === requestVersion) loading.value = false;
    }
}

function setStatus(value) {
    status.value = value;
    page.value = 1;
}

function setRange(value) {
    range.value = value;
    page.value = 1;
}

function retry() {
    void load();
}

function canCancel(order) {
    return order?.cancelable === true;
}

function openCancellation(order) {
    cancelTarget.value = order;
}

function onCancellationUpdated() {
    cancelTarget.value = null;
    cancellationCompleted.value = true;
}

async function closeCancellationCompletion() {
    cancellationCompleted.value = false;
    if (orderNumber.value) {
        await router.push('/mypage/orders');
    } else {
        await load();
    }
}

function continuePayment(order) {
    if (
        order.orderStatus === 'PENDING_PAYMENT' &&
        Date.parse(order.paymentExpiresAt) > Date.now()
    ) {
        router.push(`/payment/pending/${encodeURIComponent(order.orderNumber)}`);
    }
}

function canContinuePayment(order) {
    return (
        order.orderStatus === 'PENDING_PAYMENT' && Date.parse(order.paymentExpiresAt) > Date.now()
    );
}

async function copyTrackingNumber() {
    if (!delivery.value?.trackingNumber) return;
    try {
        await navigator.clipboard.writeText(delivery.value.trackingNumber);
    } catch {
        error.value = '운송장 번호를 복사하지 못했습니다.';
    }
}
</script>

<template>
    <AccountLayout>
        <PageHead eyebrow="MY ORDERS" :title="orderNumber ? '주문 상세' : '주문 내역'" />

        <div v-if="loading" class="oh-feedback" role="status">주문 정보를 불러오는 중입니다.</div>
        <div v-else-if="error" class="oh-feedback oh-error" role="alert">
            <p>{{ error }}</p>
            <button class="btn" type="button" @click="retry">다시 시도</button>
        </div>

        <template v-else-if="orderNumber && detail">
            <button class="oh-back" type="button" @click="router.push('/mypage/orders')">
                ← 주문내역
            </button>
            <header class="oh-detail-head">
                <div>
                    <p class="oh-eyebrow">ORDER</p>
                    <h2>{{ orderStatusLabel(detail.orderStatus, detail.deliveryStatus) }}</h2>
                </div>
                <div class="oh-detail-actions">
                    <button
                        v-if="canCancel(detail)"
                        class="btn"
                        type="button"
                        @click="openCancellation(detail)"
                    >
                        주문 취소
                    </button>
                    <div class="oh-order-number">
                        <span>주문번호</span><strong>{{ detail.orderNumber }}</strong
                        ><span>{{ formatOrderDate(detail.createdAt) }}</span>
                    </div>
                </div>
            </header>
            <p v-if="detail.cancellationStatus" class="oh-cancel-status">
                {{ cancellationStatusLabel(detail.cancellationStatus) }}
                <span v-if="detail.cancelReason"> · {{ detail.cancelReason }}</span>
                <span
                    v-if="detail.cancellationStatus === 'COMPLETED' && detail.cancelAmount != null"
                >
                    · {{ formatOrderWon(detail.cancelAmount) }} 취소
                </span>
            </p>
            <section v-if="steps.length" class="oh-timeline" aria-label="배송 진행 단계">
                <div
                    v-for="step in steps"
                    :key="step.key"
                    :class="['oh-step', { active: step.active }]"
                >
                    <i aria-hidden="true"></i><span>{{ step.label }}</span>
                </div>
            </section>
            <section class="oh-section">
                <h2>주문 상품</h2>
                <article
                    v-for="(item, index) in detail.items || []"
                    :key="item.orderItemId || index"
                    class="oh-product"
                >
                    <RouterLink
                        v-if="item.productId"
                        :to="`/products/${item.productId}`"
                        class="oh-image"
                    >
                        <img
                            v-if="item.imageUrl"
                            :src="item.imageUrl"
                            :alt="item.productName"
                            @error="$event.target.hidden = true"
                        />
                        <span>THE FIT</span>
                    </RouterLink>
                    <div v-else class="oh-image">
                        <img
                            v-if="item.imageUrl"
                            :src="item.imageUrl"
                            :alt="item.productName"
                            @error="$event.target.hidden = true"
                        /><span>THE FIT</span>
                    </div>
                    <div class="oh-product-info">
                        <RouterLink
                            v-if="item.productId"
                            :to="`/products/${item.productId}`"
                            class="oh-product-name"
                            >{{ item.productName }}</RouterLink
                        >
                        <strong v-else class="oh-product-name">{{ item.productName }}</strong>
                        <p>
                            {{
                                [
                                    item.color !== 'DEFAULT' ? item.color : '',
                                    item.size,
                                    `${item.quantity}개`,
                                ]
                                    .filter(Boolean)
                                    .join(' · ')
                            }}
                        </p>
                    </div>
                    <strong class="oh-product-price">{{ formatOrderWon(item.totalPrice) }}</strong>
                </article>
                <p v-if="!detail.items?.length" class="oh-muted">
                    주문 상품 정보를 찾을 수 없습니다.
                </p>
            </section>
            <section class="oh-detail-grid">
                <div class="oh-section">
                    <h2>배송 정보</h2>
                    <template v-if="delivery || detail.deliveryStatus">
                        <p
                            v-if="
                                (delivery?.deliveryStatus || detail.deliveryStatus) === 'PREPARING'
                            "
                            class="oh-muted"
                        >
                            상품을 준비하고 있습니다. 운송장 정보는 발송 후 등록됩니다.
                        </p>
                        <p v-if="delivery?.carrier || detail.carrier">
                            {{ delivery?.carrier || detail.carrier }}
                        </p>
                        <p
                            v-if="delivery?.trackingNumber || detail.trackingNumber"
                            class="oh-tracking"
                        >
                            운송장 {{ delivery?.trackingNumber || detail.trackingNumber }}
                            <button class="oh-copy" type="button" @click="copyTrackingNumber">
                                복사
                            </button>
                        </p>
                        <p v-if="delivery?.deliveredAt || detail.deliveredAt">
                            배송 완료
                            {{ formatOrderDate(delivery?.deliveredAt || detail.deliveredAt) }}
                        </p>
                    </template>
                    <p v-else class="oh-muted">결제가 완료되면 배송 정보를 확인할 수 있습니다.</p>
                    <p class="oh-address">
                        {{ detail.recipientName }} · {{ maskPhone(detail.recipientPhone) }}
                    </p>
                    <p>
                        ({{ detail.postalCode }}) {{ detail.address }}
                        {{ detail.addressDetail || '' }}
                    </p>
                    <p v-if="detail.deliveryRequest">요청사항 · {{ detail.deliveryRequest }}</p>
                </div>
                <div class="oh-section oh-payment">
                    <h2>결제 정보</h2>
                    <dl>
                        <div>
                            <dt>상품 금액</dt>
                            <dd>{{ formatOrderWon(detail.totalProductAmount) }}</dd>
                        </div>
                        <div>
                            <dt>배송비</dt>
                            <dd>
                                {{
                                    Number(detail.shippingFee) === 0
                                        ? '무료배송'
                                        : formatOrderWon(detail.shippingFee)
                                }}
                            </dd>
                        </div>
                        <div>
                            <dt>결제 상태</dt>
                            <dd>{{ paymentStatusLabel(detail.paymentStatus) }}</dd>
                        </div>
                        <div v-if="detail.paymentMethod">
                            <dt>결제 수단</dt>
                            <dd>{{ detail.paymentMethod }}</dd>
                        </div>
                        <div v-if="detail.paidAt">
                            <dt>결제 완료</dt>
                            <dd>{{ formatOrderDate(detail.paidAt) }}</dd>
                        </div>
                        <div class="oh-total">
                            <dt>최종 금액</dt>
                            <dd>{{ formatOrderWon(detail.totalAmount) }}</dd>
                        </div>
                    </dl>
                </div>
            </section>
        </template>

        <template v-else-if="!orderNumber">
            <div class="oh-list-toolbar">
                <strong>{{ totalElements.toLocaleString('ko-KR') }}건</strong>
                <div class="oh-filters">
                    <label
                        >주문 상태
                        <select :value="status" @change="setStatus($event.target.value)">
                            <option value="">전체</option>
                            <option value="PENDING_PAYMENT">결제 대기</option>
                            <option value="PAYMENT_PROCESSING">결제 확인 중</option>
                            <option value="PAID">결제 완료</option>
                            <option value="PREPARING">배송 준비</option>
                            <option value="SHIPPING">배송 중</option>
                            <option value="DELIVERED">배송 완료</option>
                            <option value="CANCEL_PENDING">취소 진행</option>
                            <option value="CANCELED">취소 완료</option>
                            <option value="PAYMENT_FAILED">결제 실패</option>
                            <option value="EXPIRED">결제 만료</option>
                        </select>
                    </label>
                    <label
                        >조회 기간
                        <select :value="range" @change="setRange($event.target.value)">
                            <option value="1m">최근 1개월</option>
                            <option value="3m">최근 3개월</option>
                            <option value="6m">최근 6개월</option>
                            <option value="12m">최근 1년</option>
                            <option value="all">전체 기간</option>
                            <option value="custom">직접 선택</option>
                        </select>
                    </label>
                    <template v-if="range === 'custom'"
                        ><input
                            v-model="startDate"
                            aria-label="조회 시작일"
                            type="date"
                            @change="page = 1" /><input
                            v-model="endDate"
                            aria-label="조회 종료일"
                            type="date"
                            @change="page = 1"
                    /></template>
                </div>
            </div>
            <div v-if="!historyItems.length" class="oh-empty">
                {{ totalElements ? '해당 조건의 주문이 없습니다.' : '주문 내역이 없습니다.' }}
            </div>
            <article v-for="order in historyItems" :key="order.orderNumber" class="oh-card">
                <header class="oh-card-head">
                    <div>
                        <strong>{{ formatOrderDate(order.createdAt, false) }}</strong><span>{{
                            order.orderNumber
                        }}</span>
                    </div>
                    <span
                        :class="['oh-badge', `state-${order.deliveryStatus || order.orderStatus}`]"
                        >{{ orderStatusLabel(order.orderStatus, order.deliveryStatus) }}</span
                    >
                </header>
                <div
                    v-for="(item, index) in order.items || []"
                    :key="`${order.orderNumber}-${index}`"
                    class="oh-product"
                >
                    <RouterLink
                        v-if="item.productId"
                        :to="`/products/${item.productId}`"
                        class="oh-image"
                        ><img
                            v-if="item.imageUrl"
                            :src="item.imageUrl"
                            :alt="item.productName"
                            @error="$event.target.hidden = true"
                        /><span>THE FIT</span></RouterLink
                    >
                    <div v-else class="oh-image">
                        <img
                            v-if="item.imageUrl"
                            :src="item.imageUrl"
                            :alt="item.productName"
                            @error="$event.target.hidden = true"
                        /><span>THE FIT</span>
                    </div>
                    <div class="oh-product-info">
                        <strong class="oh-product-name">{{ item.productName }}</strong>
                        <p>
                            {{
                                [
                                    item.color !== 'DEFAULT' ? item.color : '',
                                    item.size,
                                    `${item.quantity}개`,
                                ]
                                    .filter(Boolean)
                                    .join(' · ')
                            }}
                        </p>
                    </div>
                    <strong class="oh-product-price">{{ formatOrderWon(item.totalPrice) }}</strong>
                </div>
                <footer class="oh-card-foot">
                    <strong>{{ formatOrderWon(order.totalAmount) }}</strong>
                    <div>
                        <button
                            v-if="canContinuePayment(order)"
                            class="btn btn-primary"
                            type="button"
                            @click="continuePayment(order)"
                        >
                            결제 이어하기
                        </button>
                        <RouterLink
                            class="btn"
                            :to="`/mypage/orders/${encodeURIComponent(order.orderNumber)}`"
                            >주문 상세보기</RouterLink
                        >
                        <RouterLink
                            v-if="order.deliveryStatus"
                            class="btn"
                            :to="`/mypage/orders/${encodeURIComponent(order.orderNumber)}`"
                            >배송 조회</RouterLink
                        >
                        <button
                            v-if="canCancel(order)"
                            class="btn"
                            type="button"
                            @click="openCancellation(order)"
                        >
                            주문 취소
                        </button>
                    </div>
                </footer>
            </article>
            <nav v-if="pages > 1" class="oh-pagination" aria-label="주문내역 페이지">
                <button class="btn" type="button" :disabled="page <= 1" @click="page--">
                    이전
                </button>
                <span>{{ page }} / {{ pages }}</span>
                <button class="btn" type="button" :disabled="page >= pages" @click="page++">
                    다음
                </button>
            </nav>
        </template>
        <OrderCancelModal
            :show="Boolean(cancelTarget)"
            :order="cancelTarget"
            @close="cancelTarget = null"
            @updated="onCancellationUpdated"
        />
        <ActionModal
            :open="cancellationCompleted"
            title="주문이 취소되었습니다"
            description="주문 내역에서 취소된 주문을 확인할 수 있습니다."
            variant="success"
            :show-cancel="false"
            @confirm="closeCancellationCompletion"
            @close="closeCancellationCompletion"
        />
    </AccountLayout>
</template>
