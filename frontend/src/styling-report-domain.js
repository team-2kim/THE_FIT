const attemptPrefix = 'the-fit:styling-report-attempt:';
const memoryAttempts = new Set();

function attemptKey(memberId, fittingId) {
    return `${attemptPrefix}${String(memberId)}:${String(fittingId)}`;
}

function reportStorage() {
    try {
        return globalThis.sessionStorage;
    } catch {
        return null;
    }
}

export function hasUnresolvedStylingReportAttempt(memberId, fittingId, storage = reportStorage()) {
    const key = attemptKey(memberId, fittingId);
    if (memoryAttempts.has(key)) return true;
    try {
        return storage?.getItem(key) === 'pending';
    } catch {
        return false;
    }
}

function markAttempt(memberId, fittingId, storage) {
    const key = attemptKey(memberId, fittingId);
    memoryAttempts.add(key);
    try {
        storage?.setItem(key, 'pending');
    } catch {
        // The in-memory marker still protects this page if sessionStorage is unavailable.
    }
}

function clearAttempt(memberId, fittingId, storage) {
    const key = attemptKey(memberId, fittingId);
    memoryAttempts.delete(key);
    try {
        storage?.removeItem(key);
    } catch {
        // The request state remains in memory for the current page.
    }
}

function isReportMissing(error) {
    return error?.status === 404 && error?.code === 'STYLING_REPORT_NOT_FOUND';
}

function isDefinitiveCreateFailure(error) {
    return (
        Number(error?.status) >= 400 &&
        Number(error?.status) < 500 &&
        ![408, 409, 429].includes(Number(error.status))
    );
}

/**
 * Reads the report before creating it. A previous ambiguous POST is never
 * repeated automatically; callers must pass allowCreateWhenMissing after an
 * explicit user retry.
 */
export async function resolveStylingReport({
    memberId,
    fittingId,
    read,
    create,
    signal,
    allowCreateWhenMissing = false,
    retryFailed = false,
    storage = reportStorage(),
}) {
    if (memberId == null || fittingId == null) throw new Error('리포트 대상이 없습니다.');

    const createReport = async () => {
        markAttempt(memberId, fittingId, storage);
        try {
            const created = await create({ signal });
            clearAttempt(memberId, fittingId, storage);
            if (created?.status !== 'COMPLETED') return created;
            try {
                return await read({ signal });
            } catch (error) {
                if (!isReportMissing(error)) throw error;
                return created;
            }
        } catch (error) {
            if (error?.name !== 'AbortError' && isDefinitiveCreateFailure(error)) {
                clearAttempt(memberId, fittingId, storage);
            }
            throw error;
        }
    };

    let state;
    try {
        state = await read({ signal });
    } catch (error) {
        if (!isReportMissing(error)) throw error;
        if (!allowCreateWhenMissing) {
            return {
                state: null,
                unresolved: hasUnresolvedStylingReportAttempt(memberId, fittingId, storage),
            };
        }
        state = await createReport();
    }

    clearAttempt(memberId, fittingId, storage);
    if (state?.status === 'FAILED' && retryFailed) state = await createReport();
    return { state, unresolved: false };
}

export function stylingReportButtonLabel(status, busy = false) {
    if (status === 'PENDING' || status === 'PROCESSING') return '스타일링 분석 중';
    if (status === 'COMPLETED') return 'AI 스타일링 리포트 보기';
    if (status === 'FAILED') return '스타일링 리포트 다시 요청';
    return busy ? '리포트 확인 중' : 'AI 스타일링 리포트';
}
