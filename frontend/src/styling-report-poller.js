export class StylingReportPollingTimeoutError extends Error {
    constructor() {
        super('리포트가 아직 처리 중입니다. 잠시 후 다시 상태를 확인해 주세요.');
        this.name = 'StylingReportPollingTimeoutError';
    }
}

function wait(ms, signal) {
    return new Promise((resolve, reject) => {
        if (signal?.aborted) {
            reject(new DOMException('Aborted', 'AbortError'));
            return;
        }

        const timer = setTimeout(() => {
            signal?.removeEventListener('abort', abort);
            resolve();
        }, ms);

        function abort() {
            clearTimeout(timer);
            reject(new DOMException('Aborted', 'AbortError'));
        }

        signal?.addEventListener('abort', abort, { once: true });
    });
}

export async function pollStylingReport({
    read,
    signal,
    onUpdate = () => {},
    intervalMs = 2500,
    timeoutMs = 10 * 60 * 1000,
    now = Date.now,
    pause = wait,
}) {
    const startedAt = now();

    while (true) {
        if (signal?.aborted) throw new DOMException('Aborted', 'AbortError');

        const state = await read({ signal });
        onUpdate(state);

        if (state.status === 'COMPLETED' || state.status === 'FAILED') return state;
        if (state.status !== 'PENDING' && state.status !== 'PROCESSING') return state;

        const remaining = timeoutMs - (now() - startedAt);
        if (remaining <= 0) throw new StylingReportPollingTimeoutError();
        await pause(Math.min(intervalMs, remaining), signal);
    }
}
