import test from 'node:test';
import assert from 'node:assert/strict';
import { createStylingReport, getStylingReport } from '../src/api/styling-report.js';

const storage = new Map();
globalThis.sessionStorage = {
    getItem: (key) => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: (key) => storage.delete(key),
};

test('리포트 생성은 본문 없는 POST를 보내고 접수 결과를 읽는다', async () => {
    let sent;
    globalThis.fetch = async (url, options) => {
        sent = { url, options };
        return new Response(
            JSON.stringify({
                success: true,
                data: { fittingId: 501, status: 'PENDING', requestId: 'request-1' },
            }),
            { status: 202 },
        );
    };

    const result = await createStylingReport(501);

    assert.equal(sent.url, '/api/virtual-fittings/501/styling-report');
    assert.equal(sent.options.method, 'POST');
    assert.equal(sent.options.body, undefined);
    assert.deepEqual(result, { fittingId: 501, status: 'PENDING', requestId: 'request-1' });
});

test('리포트 조회는 상태와 분석 데이터를 포함한 공통 응답을 반환한다', async () => {
    let sent;
    const controller = new AbortController();
    globalThis.fetch = async (url, options) => {
        sent = { url, options };
        return new Response(
            JSON.stringify({
                success: true,
                data: {
                    fittingId: 501,
                    status: 'COMPLETED',
                    analysisType: 'GENERAL',
                    summary: '전체 코디 분석',
                    productAnalyses: [],
                    stylingTips: ['톤을 맞춰 보세요'],
                    alternativeSuggestions: [],
                },
            }),
        );
    };

    const result = await getStylingReport(501, { signal: controller.signal });

    assert.equal(sent.url, '/api/virtual-fittings/501/styling-report');
    assert.equal(sent.options.method || 'GET', 'GET');
    assert.equal(sent.options.signal, controller.signal);
    assert.equal(result.analysisType, 'GENERAL');
    assert.deepEqual(result.stylingTips, ['톤을 맞춰 보세요']);
});
