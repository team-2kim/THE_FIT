import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

import { centeredMenuScrollLeft } from '../src/api/account-menu-domain.js';
import {
    getProductDetailAttributes,
    normalizeOptionalProductText,
} from '../src/api/product-detail-domain.js';

const root = new URL('../src/', import.meta.url);
const readSource = (path) => readFile(new URL(path, root), 'utf8');

test('주문 취소 모달은 컴포넌트와 PC·모바일 CSS에서 같은 fixed backdrop 클래스를 사용한다', async () => {
    const component = await readSource('components/OrderCancelModal.vue');
    const css = await readSource('assets/style.css');
    const orders = await readSource('views/Orders.vue');
    const pending = await readSource('views/PaymentPending.vue');

    assert.match(component, /<Teleport to="body">[\s\S]*class="oc-backdrop"/);
    assert.match(component, /@click\.self="close"/);
    assert.match(component, /@click="submit"/);
    const backdropRule = css.match(/\.oc-backdrop\s*\{([^}]*)\}/)?.[1] || '';
    assert.match(backdropRule, /position:\s*fixed;/);
    assert.match(backdropRule, /inset:\s*0;/);
    assert.match(backdropRule, /z-index:\s*3000;/);
    assert.match(
        css,
        /@media \(max-width: 680px\)\s*\{[\s\S]*?\.oc-backdrop\s*\{[\s\S]*?place-items:\s*end center;/,
    );
    assert.doesNotMatch(css, /\.oh-backdrop\b/);
    assert.match(component, /document\.body\.style\.overflow = 'hidden'/);
    assert.match(component, /document\.body\.style\.overflow = previousBodyOverflow/);
    assert.match(component, /document\.contains\(previousActiveElement\)/);
    assert.match(component, /event\.key === 'Escape'/);
    assert.match(component, /event\.key !== 'Tab'/);
    assert.match(orders, /<OrderCancelModal/);
    assert.match(pending, /<OrderCancelModal/);
});

test('삭제 및 전체 해제 모달은 취소부터, 성공 안내는 확인부터 포커스한다', async () => {
    const modal = await readSource('components/ActionModal.vue');
    const photo = await readSource('views/Photo.vue');
    const wishlist = await readSource('views/Wishlist.vue');
    const cancel = await readSource('components/OrderCancelModal.vue');

    assert.match(modal, /initialFocus:\s*\{\s*type:\s*String,\s*default:\s*'confirm'/);
    assert.match(modal, /props\.initialFocus === 'cancel'/);
    assert.match(modal, /ref="cancelButton"/);
    assert.match(modal, /ref="confirmButton"/);
    assert.match(modal, /focusGeneration/);
    assert.match(photo, /initial-focus="cancel"/);
    assert.match(wishlist, /initial-focus="cancel"/);
    assert.match(
        photo,
        /description="전신사진을 삭제하면 가상피팅을 이용하기 위해 새로운 사진을 등록해야 해요\. 기존 가상피팅 결과와 저장한 착장은 그대로 유지돼요\."/,
    );
    assert.match(photo, /confirm-label="사진 삭제"/);
    assert.match(photo, /variant="success"/);
    assert.match(cancel, /ref="dialogTitle" id="oc-title" tabindex="-1"/);
    assert.match(cancel, /dialogTitle\.value\?\.focus\(\)/);
});

test('활성 마이페이지 메뉴만 가로 스크롤 안에서 중앙으로 오고 reduced motion을 따른다', async () => {
    const layout = await readSource('components/AccountLayout.vue');
    const css = await readSource('assets/style.css');

    assert.equal(
        centeredMenuScrollLeft({
            currentScrollLeft: 0,
            containerLeft: 0,
            itemLeft: 490,
            containerWidth: 336,
            itemWidth: 90,
            maxScrollLeft: 700,
        }),
        367,
    );
    assert.equal(
        centeredMenuScrollLeft({
            currentScrollLeft: 0,
            containerLeft: 0,
            itemLeft: 0,
            containerWidth: 336,
            itemWidth: 90,
            maxScrollLeft: 700,
        }),
        0,
    );
    assert.equal(
        centeredMenuScrollLeft({
            currentScrollLeft: 600,
            containerLeft: 0,
            itemLeft: 490,
            containerWidth: 336,
            itemWidth: 90,
            maxScrollLeft: 700,
        }),
        700,
    );
    assert.match(layout, /watch\([\s\S]*?\(\) => route\.fullPath/);
    assert.match(
        layout,
        /nav\.scrollTo\(\{ left: target, behavior: reducedMotion \? 'auto' : 'smooth' \}\)/,
    );
    assert.match(layout, /window\.addEventListener\('resize', revealActiveMenu/);
    assert.match(layout, /removeEventListener\('scroll', updateMenuOverflow\)/);
    assert.match(css, /\.account-sidebar-nav-shell\.can-scroll-after::after/);
    assert.doesNotMatch(layout, /scrollIntoView\(/);
});

test('상품 상세에서 비어 있는 선택 정보는 제외하고 실제 값만 표시한다', async () => {
    const detail = await readSource('views/Detail.vue');
    assert.equal(normalizeOptionalProductText(null), '');
    assert.equal(normalizeOptionalProductText(undefined), '');
    assert.equal(normalizeOptionalProductText('  \t '), '');
    assert.equal(normalizeOptionalProductText('  레귤러 핏  '), '레귤러 핏');
    assert.deepEqual(
        getProductDetailAttributes({
            fit: '  오버핏 ',
            length: '',
            neckline: null,
            material: '면 100%',
        }),
        [
            { label: '핏', key: 'fit', value: '오버핏' },
            { label: '소재', key: 'material', value: '면 100%' },
        ],
    );
    assert.deepEqual(getProductDetailAttributes({ fit: ' ', length: null }), []);
    assert.match(detail, /<dl v-if="detailAttributes\.length" class="attribute-list">/);
    assert.doesNotMatch(detail, /p\[k\]\s*\?\?\s*'정보 없음'/);
});

test('주문서 배송지 변경·수정 조작 영역은 44px 높이를 확보한다', async () => {
    const checkout = await readSource('views/Checkout.vue');
    const css = await readSource('assets/style.css');

    assert.match(checkout, /class="text-button checkout-address-toggle"/);
    assert.match(checkout, /class="text-button checkout-edit-address"/);
    assert.match(
        css,
        /\.checkout-address-toggle,[\s\S]*?\.checkout-address-choice-actions \.text-button\s*\{[\s\S]*?min-height:\s*44px;/,
    );
    assert.match(css, /\.checkout-address-choice-actions\s*\{[\s\S]*?gap:\s*4px;/);
});
