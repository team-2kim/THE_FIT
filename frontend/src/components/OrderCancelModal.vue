<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { cancelOrder, getOrderCancellation } from '../api/order.js';
import {
    CANCELLATION_REASONS,
    cancellationReasonMessage,
    cancellationStatusLabel,
} from '../api/order-cancellation-domain.js';
import { formatOrderWon } from '../api/order-history-domain.js';

const props = defineProps({
    show: { type: Boolean, default: false },
    order: { type: Object, default: null },
});
const emit = defineEmits(['close', 'updated']);
const selectedReason = ref('단순 변심');
const otherReason = ref('');
const submitting = ref(false);
const checking = ref(false);
const message = ref('');
const result = ref(null);
const requestId = ref('');
const dialog = ref(null);
const dialogTitle = ref(null);
let pollTimer = null;
let pollInFlight = false;
let previousActiveElement = null;
let previousBodyOverflow = '';
let scrollLocked = false;
let dialogGeneration = 0;

const reason = computed(() =>
    selectedReason.value === '기타' ? otherReason.value.trim() : selectedReason.value,
);
const reasonValid = computed(
    () =>
        Boolean(reason.value) && reason.value.length <= 200 && !submitting.value && !checking.value,
);
const unpaid = computed(() => props.order?.orderStatus === 'PENDING_PAYMENT');
const cancelAmount = computed(() => (unpaid.value ? 0 : Number(props.order?.totalAmount || 0)));

watch(
    () => props.show,
    async (open) => {
        const generation = ++dialogGeneration;
        if (!open) {
            stopPolling();
            restoreDialogState();
            return;
        }
        previousActiveElement = document.activeElement;
        previousBodyOverflow = document.body.style.overflow;
        document.body.style.overflow = 'hidden';
        scrollLocked = true;
        window.addEventListener('keydown', onKeydown);
        selectedReason.value = '단순 변심';
        otherReason.value = '';
        message.value = '';
        result.value = null;
        requestId.value = '';
        await nextTick();
        if (props.show && generation === dialogGeneration) dialogTitle.value?.focus();
        void refreshExisting();
    },
    { flush: 'post' },
);

onBeforeUnmount(() => {
    stopPolling();
    restoreDialogState();
});

function close() {
    if (submitting.value) return;
    stopPolling();
    emit('close');
}

function makeRequestId() {
    if (requestId.value) return requestId.value;
    if (!globalThis.crypto?.randomUUID) throw new Error('취소 요청을 안전하게 시작할 수 없습니다.');
    requestId.value = globalThis.crypto.randomUUID();
    return requestId.value;
}

async function refreshExisting() {
    if (!props.order?.orderNumber) return;
    checking.value = true;
    try {
        const current = await getOrderCancellation(props.order.orderNumber);
        applyResult(current);
    } catch (error) {
        if (error.status !== 404)
            message.value = error.message || '취소 상태를 확인하지 못했습니다.';
    } finally {
        checking.value = false;
    }
}

async function submit() {
    if (!reasonValid.value || !props.order?.orderNumber) return;
    submitting.value = true;
    message.value = '';
    try {
        const response = await cancelOrder(props.order.orderNumber, {
            cancellationRequestId: makeRequestId(),
            cancelReason: reason.value,
        });
        applyResult(response.data);
        if (response.status === 202) schedulePoll();
    } catch (error) {
        // A lost response is resolved with GET only. The POST is never automatically replayed.
        try {
            const current = await getOrderCancellation(props.order.orderNumber);
            applyResult(current);
            if (['PROCESSING', 'UNKNOWN'].includes(current.cancellationStatus)) schedulePoll();
        } catch (lookupError) {
            message.value =
                lookupError.status === 404
                    ? '취소 요청 결과가 아직 확인되지 않았습니다. 잠시 후 상태를 다시 확인해 주세요.'
                    : error.message || '취소 결과를 확인하지 못했습니다.';
        }
    } finally {
        submitting.value = false;
    }
}

function applyResult(next) {
    result.value = next;
    if (next?.cancellationStatus === 'COMPLETED') {
        stopPolling();
        emit('updated', next);
    } else if (['PROCESSING', 'UNKNOWN'].includes(next?.cancellationStatus)) {
        message.value = next.message || cancellationStatusLabel(next.cancellationStatus);
        schedulePoll();
    } else if (next?.cancellationStatus === 'FAILED') {
        stopPolling();
        message.value = next.message || '취소가 완료되지 않았습니다.';
        requestId.value = '';
    }
}

function schedulePoll() {
    stopPolling();
    pollTimer = setTimeout(() => void poll(), 4000);
}

async function poll() {
    if (pollInFlight || !props.show || !props.order?.orderNumber) return;
    pollInFlight = true;
    try {
        const current = await getOrderCancellation(props.order.orderNumber);
        applyResult(current);
    } catch {
        message.value = '취소 결과를 확인하고 있습니다. 연결이 복구되면 다시 조회합니다.';
        schedulePoll();
    } finally {
        pollInFlight = false;
    }
}

function stopPolling() {
    if (pollTimer) clearTimeout(pollTimer);
    pollTimer = null;
}

function onKeydown(event) {
    if (event.key === 'Escape') {
        event.preventDefault();
        close();
        return;
    }
    if (event.key !== 'Tab' || !dialog.value) return;

    const focusable = [
        ...dialog.value.querySelectorAll(
            'button:not(:disabled), select:not(:disabled), textarea:not(:disabled), [href], input:not(:disabled), [tabindex]:not([tabindex="-1"])',
        ),
    ].filter((element) => element.getClientRects().length > 0);
    if (!focusable.length) {
        event.preventDefault();
        dialogTitle.value?.focus();
        return;
    }

    const first = focusable[0];
    const last = focusable.at(-1);
    if (
        event.shiftKey &&
        (document.activeElement === first || !dialog.value.contains(document.activeElement))
    ) {
        event.preventDefault();
        last.focus();
    } else if (
        !event.shiftKey &&
        (document.activeElement === last || !dialog.value.contains(document.activeElement))
    ) {
        event.preventDefault();
        first.focus();
    }
}

function restoreDialogState() {
    dialogGeneration += 1;
    window.removeEventListener('keydown', onKeydown);
    if (!scrollLocked) return;
    document.body.style.overflow = previousBodyOverflow;
    scrollLocked = false;
    if (previousActiveElement && document.contains(previousActiveElement)) {
        previousActiveElement.focus?.();
    }
    previousActiveElement = null;
}
</script>

<template>
    <Teleport to="body">
        <div v-if="show" class="oc-backdrop" @click.self="close">
            <section
                ref="dialog"
                class="oc-modal"
                role="dialog"
                aria-modal="true"
                aria-labelledby="oc-title"
                aria-describedby="oc-description"
                tabindex="-1"
            >
                <button
                    class="oc-close"
                    type="button"
                    aria-label="닫기"
                    :disabled="submitting"
                    @click="close"
                >
                    ×
                </button>
                <p class="oc-eyebrow">ORDER CANCELLATION</p>
                <h2 ref="dialogTitle" id="oc-title" tabindex="-1">주문을 취소하시겠어요?</h2>
                <p id="oc-description" class="oc-copy">{{ cancellationReasonMessage(order) }}</p>

                <div class="oc-order">
                    <strong>{{ order?.orderNumber }}</strong>
                    <article v-for="(item, index) in (order?.items || []).slice(0, 3)" :key="index">
                        <div class="oc-image">
                            <img
                                v-if="item.imageUrl"
                                :src="item.imageUrl"
                                :alt="item.productName"
                            />
                            <span v-else>THE FIT</span>
                        </div>
                        <div class="oc-item-info">
                            <span>{{ item.productName }}</span>
                            <small>{{ item.size }} · {{ item.quantity }}개</small>
                        </div>
                    </article>
                    <p v-if="order?.items?.length > 3" class="oc-copy">
                        외 {{ order.items.length - 3 }}개 상품
                    </p>
                </div>

                <label class="oc-label" for="oc-reason">취소 사유</label>
                <select
                    id="oc-reason"
                    v-model="selectedReason"
                    :disabled="result?.cancellationStatus && result.cancellationStatus !== 'FAILED'"
                >
                    <option v-for="option in CANCELLATION_REASONS" :key="option" :value="option">
                        {{ option }}
                    </option>
                </select>
                <textarea
                    v-if="selectedReason === '기타'"
                    v-model="otherReason"
                    maxlength="200"
                    rows="3"
                    placeholder="취소 사유를 입력해 주세요."
                    aria-label="기타 취소 사유"
                />
                <small v-if="selectedReason === '기타'" class="oc-count"
                    >{{ otherReason.length }}/200</small
                >

                <div class="oc-amount">
                    <span>{{ unpaid ? '취소 금액' : '취소 예정 금액' }}</span>
                    <strong>{{ formatOrderWon(cancelAmount) }}</strong>
                </div>
                <p class="oc-warning">주문 취소 후에는 되돌릴 수 없습니다.</p>
                <p v-if="message" class="oc-message" role="status">{{ message }}</p>

                <div class="oc-actions">
                    <button class="btn" type="button" :disabled="submitting" @click="close">
                        돌아가기
                    </button>
                    <button
                        class="btn btn-primary"
                        type="button"
                        :disabled="
                            !reasonValid ||
                            Boolean(result && result.cancellationStatus !== 'FAILED')
                        "
                        @click="submit"
                    >
                        {{ submitting ? '요청 중' : checking ? '확인 중' : '주문 취소 확정' }}
                    </button>
                </div>
            </section>
        </div>
    </Teleport>
</template>
