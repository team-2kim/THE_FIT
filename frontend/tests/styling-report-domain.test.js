import test from 'node:test';
import assert from 'node:assert/strict';
import {
    hasUnresolvedStylingReportAttempt,
    resolveStylingReport,
    stylingReportButtonLabel,
} from '../src/styling-report-domain.js';

function storage() {
    const values = new Map();
    return {
        getItem: (key) => values.get(key) ?? null,
        setItem: (key, value) => values.set(key, value),
        removeItem: (key) => values.delete(key),
    };
}

function missingReport() {
    return Object.assign(new Error('not found'), {
        status: 404,
        code: 'STYLING_REPORT_NOT_FOUND',
    });
}

test('기존 리포트를 먼저 조회하고 완료 결과가 있으면 생성 POST를 호출하지 않는다', async () => {
    let creates = 0;
    const result = await resolveStylingReport({
        memberId: 7,
        fittingId: 41,
        read: async () => ({ status: 'COMPLETED', summary: '기존 결과' }),
        create: async () => {
            creates++;
        },
        storage: storage(),
    });

    assert.equal(result.state.summary, '기존 결과');
    assert.equal(creates, 0);
});

test('리포트가 없는 첫 진입에서는 POST 한 번으로 비동기 요청을 시작한다', async () => {
    let creates = 0;
    const result = await resolveStylingReport({
        memberId: 7,
        fittingId: 42,
        read: async () => {
            throw missingReport();
        },
        create: async () => {
            creates++;
            return { status: 'PENDING' };
        },
        allowCreateWhenMissing: true,
        storage: storage(),
    });

    assert.equal(result.state.status, 'PENDING');
    assert.equal(creates, 1);
});

test('POST 응답이 불명확하면 재진입 시 상태 조회만 하고 자동 POST를 반복하지 않는다', async () => {
    const session = storage();
    let creates = 0;
    await assert.rejects(
        resolveStylingReport({
            memberId: 7,
            fittingId: 43,
            read: async () => {
                throw missingReport();
            },
            create: async () => {
                creates++;
                throw new TypeError('network failed');
            },
            allowCreateWhenMissing: true,
            storage: session,
        }),
        /network failed/,
    );

    const reopened = await resolveStylingReport({
        memberId: 7,
        fittingId: 43,
        read: async () => {
            throw missingReport();
        },
        create: async () => {
            creates++;
            return { status: 'PENDING' };
        },
        storage: session,
    });

    assert.equal(reopened.state, null);
    assert.equal(reopened.unresolved, true);
    assert.equal(creates, 1);
    assert.equal(hasUnresolvedStylingReportAttempt(7, 43, session), true);
});

test('응답이 불명확한 요청은 명시적으로 다시 시도할 때 조회 후 같은 대상에 생성 요청을 보낸다', async () => {
    const session = storage();
    let creates = 0;
    await assert.rejects(
        resolveStylingReport({
            memberId: 7,
            fittingId: 44,
            read: async () => {
                throw missingReport();
            },
            create: async () => {
                throw new TypeError('network failed');
            },
            allowCreateWhenMissing: true,
            storage: session,
        }),
    );

    const result = await resolveStylingReport({
        memberId: 7,
        fittingId: 44,
        read: async () => {
            throw missingReport();
        },
        create: async () => {
            creates++;
            return { status: 'PENDING' };
        },
        allowCreateWhenMissing: true,
        storage: session,
    });

    assert.equal(result.state.status, 'PENDING');
    assert.equal(creates, 1);
    assert.equal(hasUnresolvedStylingReportAttempt(7, 44, session), false);
});

test('기존 FAILED 리포트는 자동 재생성하지 않고 사용자가 재시도할 때만 요청한다', async () => {
    let creates = 0;
    const options = {
        memberId: 7,
        fittingId: 45,
        read: async () => ({ status: 'FAILED', errorCode: 'STYLING_REPORT_TIMEOUT' }),
        create: async () => {
            creates++;
            return { status: 'PENDING' };
        },
        storage: storage(),
    };

    assert.equal((await resolveStylingReport(options)).state.status, 'FAILED');
    assert.equal(creates, 0);
    assert.equal(
        (await resolveStylingReport({ ...options, retryFailed: true })).state.status,
        'PENDING',
    );
    assert.equal(creates, 1);
});

test('리포트 버튼 문구는 분석 상태에 맞게 바뀐다', () => {
    assert.equal(stylingReportButtonLabel('', false), 'AI 스타일링 리포트');
    assert.equal(stylingReportButtonLabel('PROCESSING'), '스타일링 분석 중');
    assert.equal(stylingReportButtonLabel('COMPLETED'), 'AI 스타일링 리포트 보기');
    assert.equal(stylingReportButtonLabel('', true), '리포트 확인 중');
});
