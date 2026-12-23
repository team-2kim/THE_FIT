import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const resultPath = new URL('../src/views/FittingResult.vue', import.meta.url);
const closetPath = new URL('../src/views/Closet.vue', import.meta.url);
const modalPath = new URL('../src/components/StylingReportModal.vue', import.meta.url);

test('피팅 결과에서 한 번 클릭하면 공통 리포트 모달을 연다', async () => {
    const result = await readFile(resultPath, 'utf8');
    assert.match(result, /@click="openReport"/);
    assert.match(result, /<StylingReportModal[\s\S]*?:open="reportOpen"/);
    assert.doesNotMatch(result, /to="\/fitting\/results\/[^\"]+\/report"/);
    assert.match(result, /legacyReportRoute/);
});

test('리포트 모달은 접근성 및 단일 요청·늦은 응답 보호를 유지한다', async () => {
    const modal = await readFile(modalPath, 'utf8');
    assert.match(modal, /role="dialog"/);
    assert.match(modal, /aria-modal="true"/);
    assert.match(modal, /@keydown\.esc/);
    assert.match(modal, /@keydown\.tab/);
    assert.match(modal, /if \(isWorking\.value/);
    assert.match(modal, /currentRun\(run, signal\)/);
    assert.doesNotMatch(modal, /v-html/);
});

test('결과와 보관함에서 장바구니 모달과 리포트 모달이 함께 열리지 않는다', async () => {
    const result = await readFile(resultPath, 'utf8');
    const closet = await readFile(closetPath, 'utf8');
    assert.match(result, /function openReport\(\) \{\s*outfitCartOpen\.value = false;/);
    assert.match(result, /function openOutfitCart\(\) \{\s*reportOpen\.value = false;/);
    assert.match(closet, /function openReport\(item\) \{\s*outfitCartTarget\.value = null;/);
    assert.match(closet, /function openOutfitCart\(item\) \{\s*reportTarget\.value = null;/);
});

test('Mock 미리보기는 리포트를 실제 생성하지 않고 명확한 안내를 표시한다', async () => {
    const modal = await readFile(modalPath, 'utf8');
    assert.match(modal, /if \(isWorking\.value \|\| props\.mock/);
    assert.match(modal, /mode === 'mock'/);
    assert.match(modal, /실제 AI 분석은 연결되지 않았습니다/);
});
