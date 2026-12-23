<script setup>
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';

const props = defineProps({
    open: { type: Boolean, default: false },
    eyebrow: { type: String, default: '' },
    title: { type: String, required: true },
    description: { type: String, default: '' },
    confirmLabel: { type: String, default: '확인' },
    cancelLabel: { type: String, default: '취소' },
    showCancel: { type: Boolean, default: true },
    initialFocus: { type: String, default: 'confirm' },
    busy: { type: Boolean, default: false },
    error: { type: String, default: '' },
    variant: { type: String, default: 'confirm' },
});

const emit = defineEmits(['confirm', 'close']);
const dialog = ref(null);
const cancelButton = ref(null);
const confirmButton = ref(null);
let previousActiveElement = null;
let previousBodyOverflow = '';
let focusGeneration = 0;
let modalActive = false;

function close() {
    if (!props.busy) emit('close');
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
            'button:not(:disabled), [href], input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex="-1"])',
        ),
    ].filter((element) => element.getClientRects().length > 0);
    if (!focusable.length) {
        event.preventDefault();
        dialog.value.focus();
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

function cleanup() {
    focusGeneration += 1;
    window.removeEventListener('keydown', onKeydown);
    if (!modalActive) return;
    if (document.body) document.body.style.overflow = previousBodyOverflow;
    modalActive = false;
    if (previousActiveElement && document.contains(previousActiveElement)) {
        previousActiveElement.focus?.();
    }
    previousActiveElement = null;
}

watch(
    () => props.open,
    async (open) => {
        const generation = ++focusGeneration;
        if (open) {
            previousActiveElement = document.activeElement;
            previousBodyOverflow = document.body.style.overflow;
            document.body.style.overflow = 'hidden';
            modalActive = true;
            window.addEventListener('keydown', onKeydown);
            await nextTick();
            if (!props.open || generation !== focusGeneration) return;
            if (props.initialFocus === 'dialog') dialog.value?.focus();
            else if (props.initialFocus === 'cancel')
                (cancelButton.value || confirmButton.value)?.focus();
            else confirmButton.value?.focus();
        } else {
            cleanup();
        }
    },
    { flush: 'post', immediate: true },
);

onBeforeUnmount(cleanup);
</script>

<template>
    <Teleport to="body">
        <Transition name="action-modal">
            <div v-if="open" class="action-modal-backdrop" @click.self="close">
                <section
                    ref="dialog"
                    class="action-modal-dialog"
                    :class="{ 'is-success': variant === 'success' }"
                    role="dialog"
                    aria-modal="true"
                    aria-labelledby="action-modal-title"
                    aria-describedby="action-modal-description"
                    tabindex="-1"
                >
                    <button
                        class="action-modal-close"
                        type="button"
                        aria-label="닫기"
                        :disabled="busy"
                        @click="close"
                    >
                        <svg viewBox="0 0 24 24" aria-hidden="true">
                            <path d="m6 6 12 12M18 6 6 18" />
                        </svg>
                    </button>
                    <div
                        v-if="variant === 'success'"
                        class="action-modal-success-icon"
                        aria-hidden="true"
                    >
                        <svg viewBox="0 0 48 48">
                            <circle cx="24" cy="24" r="20" />
                            <path d="m14 24 7 7 14-15" />
                        </svg>
                    </div>
                    <p v-if="eyebrow" class="eyebrow">{{ eyebrow }}</p>
                    <h2 id="action-modal-title">{{ title }}</h2>
                    <p id="action-modal-description" class="action-modal-description">
                        {{ description }}
                    </p>
                    <p v-if="error" class="error-text action-modal-error" role="alert">
                        {{ error }}
                    </p>
                    <div class="action-modal-actions">
                        <button
                            ref="cancelButton"
                            v-if="showCancel"
                            class="btn"
                            type="button"
                            :disabled="busy"
                            @click="close"
                        >
                            {{ cancelLabel }}
                        </button>
                        <button
                            ref="confirmButton"
                            class="btn btn-primary"
                            type="button"
                            :disabled="busy"
                            @click="emit('confirm')"
                        >
                            {{ busy ? '처리 중…' : confirmLabel }}
                        </button>
                    </div>
                </section>
            </div>
        </Transition>
    </Teleport>
</template>
