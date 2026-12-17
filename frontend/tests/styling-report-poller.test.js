import test from 'node:test';
import assert from 'node:assert/strict';
import {
    pollStylingReport,
    StylingReportPollingTimeoutError,
} from '../src/styling-report-poller.js';

test('PENDING과 PROCESSING을 순차 조회하고 완료 결과를 반환한다', async () => {
    const states = [
        { status: 'PENDING' },
        { status: 'PROCESSING' },
        { status: 'COMPLETED', summary: '완료' },
    ];
    let active = 0;
    let maxActive = 0;
    const updates = [];
    const result = await pollStylingReport({
        read: async () => {
            active++;
            maxActive = Math.max(maxActive, active);
            await Promise.resolve();
            active--;
            return states.shift();
        },
        intervalMs: 1,
        pause: async () => {},
        onUpdate: (state) => updates.push(state.status),
    });

    assert.equal(result.summary, '완료');
    assert.deepEqual(updates, ['PENDING', 'PROCESSING', 'COMPLETED']);
    assert.equal(maxActive, 1);
});

test('FAILED는 정상 상태 응답으로 반환하고 추가 조회하지 않는다', async () => {
    let calls = 0;
    const result = await pollStylingReport({
        read: async () => {
            calls++;
            return { status: 'FAILED', errorCode: 'STYLING_REPORT_TIMEOUT' };
        },
    });

    assert.equal(calls, 1);
    assert.equal(result.errorCode, 'STYLING_REPORT_TIMEOUT');
});

test('브라우저 대기 제한은 서버 실패가 아닌 폴링 타임아웃으로 구분한다', async () => {
    let time = 0;
    await assert.rejects(
        pollStylingReport({
            read: async () => ({ status: 'PROCESSING' }),
            intervalMs: 10,
            timeoutMs: 10,
            now: () => time,
            pause: async (duration) => {
                time += duration;
            },
        }),
        StylingReportPollingTimeoutError,
    );
});

test('화면 이탈 시 폴링 대기를 취소한다', async () => {
    const controller = new AbortController();
    const pending = pollStylingReport({
        read: async () => ({ status: 'PENDING' }),
        signal: controller.signal,
        intervalMs: 1000,
    });
    controller.abort();

    await assert.rejects(pending, (error) => error.name === 'AbortError');
});
