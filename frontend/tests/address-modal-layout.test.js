import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const componentPath = new URL('../src/components/AddressFormModal.vue', import.meta.url);
const stylePath = new URL('../src/assets/style.css', import.meta.url);

test('주소 모달 필드는 같은 라벨 행 구조와 사용자 입력 순서를 유지한다', async () => {
    const component = await readFile(componentPath, 'utf8');
    const labels = [
        ...component.matchAll(/<label class="address-form-label"[^>]*>([\s\S]*?)<\/label\s*>/g),
    ].map(([, label]) =>
        label
            .replace(/<[^>]+>/g, '')
            .replace(/\s+/g, ' ')
            .trim(),
    );

    assert.deepEqual(labels, [
        '배송지명',
        '수령인 이름',
        '연락처',
        '우편번호',
        '기본 주소',
        '상세 주소',
    ]);
    assert.equal((component.match(/class="address-form-label-row"/g) || []).length, 6);
    assert.equal((component.match(/class="required-mark"/g) || []).length, 6);
    const gridStart = component.indexOf('<div class="address-form-grid">');
    const firstWideField = component.indexOf('id="address-line"', gridStart);
    const firstWideFieldStart = component.lastIndexOf(
        '<div class="field address-form-field',
        firstWideField,
    );
    const twoColumnFields = component.slice(gridStart, firstWideFieldStart);
    assert.equal((twoColumnFields.match(/class="field address-form-field/g) || []).length, 4);
    assert.match(
        component,
        /class="address-postal-row"[\s\S]*?id="address-postal-code"[\s\S]*?우편번호 찾기/,
    );
});

test('주소 입력 컨트롤과 우편번호 버튼은 같은 46px 높이를 사용한다', async () => {
    const styles = await readFile(stylePath, 'utf8');
    assert.match(styles, /\.address-form \.address-form-field > input\s*\{[^}]*height:\s*46px/);
    assert.match(styles, /\.address-postal-row input\s*\{[^}]*height:\s*46px/);
    assert.match(
        styles,
        /\.address-postal-row \.btn\s*\{[^}]*height:\s*46px[^}]*min-height:\s*46px/,
    );
    assert.match(
        styles,
        /\.address-form-label\s*\{[^}]*font-size:\s*13px[^}]*font-weight:\s*600[^}]*line-height:\s*1\.45/,
    );
    assert.match(styles, /\.address-form-label-row\s*\{[^}]*gap:\s*6px/);
    assert.match(styles, /\.address-form-grid\s*\{[^}]*gap:\s*12px 14px/);
});
