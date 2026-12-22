const DEFAULT_DELAYS = [0, 300, 800, 1500];

function isRetryableLookupError(error) {
    return (
        error?.status === 404 ||
        error?.status === 0 ||
        error?.status >= 500 ||
        error?.code === 'NETWORK_ERROR'
    );
}

function wait(milliseconds) {
    return new Promise((resolve) => setTimeout(resolve, milliseconds));
}

/**
 * Checks a possibly in-flight order request a finite number of times.
 * This helper never repeats the order creation POST.
 */
export async function recoverOrderRequest(
    lookup,
    orderRequestId,
    { delays = DEFAULT_DELAYS, pause = wait } = {},
) {
    if (
        typeof lookup !== 'function' ||
        !orderRequestId ||
        !Array.isArray(delays) ||
        !delays.length
    ) {
        return { status: 'error', error: new Error('주문 요청 정보를 확인할 수 없습니다.') };
    }

    let lastError = null;
    for (let index = 0; index < delays.length; index += 1) {
        if (delays[index] > 0) await pause(delays[index]);
        try {
            const order = await lookup(orderRequestId);
            if (order?.orderNumber) return { status: 'found', order };
            lastError = new Error('응답에서 주문번호를 확인할 수 없습니다.');
        } catch (error) {
            lastError = error;
            if (!isRetryableLookupError(error)) return { status: 'error', error };
        }
    }

    return {
        status: lastError?.status === 404 ? 'not-found' : 'unavailable',
        error: lastError,
    };
}
