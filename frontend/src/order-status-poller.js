import { isOrderStatusPollingComplete } from './api/order-domain.js';

export function createOrderStatusPoller({
    fetchStatus,
    onStatus,
    onError,
    intervalMs = 5000,
    maxIntervalMs = 30000,
    documentRef = globalThis.document,
    setTimeoutFn = globalThis.setTimeout,
    clearTimeoutFn = globalThis.clearTimeout,
}) {
    let active = false;
    let timer = null;
    let inFlight = null;
    let generation = 0;
    let nextDelay = intervalMs;

    function clearScheduled() {
        if (timer !== null) clearTimeoutFn(timer);
        timer = null;
    }

    function schedule(delay) {
        if (!active || timer !== null || documentRef?.hidden) return;
        timer = setTimeoutFn(() => {
            timer = null;
            void checkNow();
        }, delay);
    }

    async function checkNow() {
        if (!active || documentRef?.hidden) return null;
        if (inFlight) return inFlight;
        clearScheduled();
        const currentGeneration = generation;

        inFlight = (async () => {
            try {
                const status = await fetchStatus();
                if (currentGeneration !== generation || !active) return status;
                onStatus(status);
                if (isOrderStatusPollingComplete(status?.orderStatus)) {
                    stop();
                    return status;
                }
                nextDelay = intervalMs;
                return status;
            } catch (error) {
                if (currentGeneration === generation && active) {
                    onError(error);
                    nextDelay = Math.min(maxIntervalMs, Math.max(intervalMs, nextDelay * 2));
                }
                return null;
            } finally {
                if (currentGeneration === generation) {
                    inFlight = null;
                    schedule(nextDelay);
                }
            }
        })();
        return inFlight;
    }

    function start({ immediate = true } = {}) {
        stop();
        active = true;
        nextDelay = intervalMs;
        if (immediate) void checkNow();
        else schedule(intervalMs);
    }

    function stop() {
        active = false;
        generation += 1;
        clearScheduled();
        inFlight = null;
    }

    function onVisibilityChange() {
        if (!active) return;
        if (documentRef?.hidden) clearScheduled();
        else void checkNow();
    }

    return { start, stop, checkNow, onVisibilityChange };
}
