import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const root = new URL('../src/', import.meta.url);
const source = (path) => readFile(new URL(path, root), 'utf8');

test('전신사진 업로드 성공 후 브랜드 모달에서 마이페이지로 이동한다', async () => {
    const photo = await source('views/Photo.vue');
    assert.match(photo, /await api\.uploadPhoto\(selectedFile\)/);
    assert.match(photo, /completed\.value = true/);
    assert.match(photo, /전신사진 등록이 완료되었습니다\./);
    assert.match(photo, /전신사진 변경이 완료되었습니다\./);
    assert.match(photo, /router\.replace\('\/mypage'\)/);
    assert.doesNotMatch(photo, /\balert\s*\(|\bconfirm\s*\(/);
    assert.doesNotMatch(photo, /canvas|toDataURL|compress|resize/i);
});

test('등록 사진 삭제 확인은 기존 active-photo DELETE API만 사용한다', async () => {
    const photo = await source('views/Photo.vue');
    const api = await source('api/index.js');
    assert.match(photo, /등록한 전신사진을 삭제할까요\?/);
    assert.match(photo, /@confirm="remove"/);
    assert.match(photo, /v-if="shop\.photo"[\s\S]*?사진 삭제/);
    assert.match(
        api,
        /deletePhoto: \(\) => request\('\/members\/me\/images\/active', json\('DELETE'\)\)/,
    );
});

test('착장 보관함은 마이페이지 경로에서도 기존 Closet 화면을 재사용한다', async () => {
    const router = await source('router.js');
    const wrapper = await source('views/MypageCloset.vue');
    const layout = await source('components/AccountLayout.vue');
    const account = await source('views/Account.vue');
    const closet = await source('views/Closet.vue');
    assert.match(router, /path: '\/mypage\/closet', component: view\('MypageCloset'\)/);
    assert.match(wrapper, /<Closet embedded \/>/);
    assert.match(layout, /to: '\/mypage\/closet', label: '착장 보관함'/);
    assert.match(account, /to="\/mypage\/closet"> 착장 보관함/);
    assert.match(closet, /아직 저장한 착장이 없어요\./);
    assert.match(closet, /to="\/fitting">피팅룸으로 이동/);
});

test('가상피팅 영상은 현재 표시용이고 AI 상태 polling은 서버 응답으로 이동한다', async () => {
    const loading = await source('components/FittingLoadingVisual.vue');
    const processing = await source('views/FittingProcessing.vue');
    const styles = await source('assets/style.css');
    assert.match(loading, /src="\/videos\/blush-fit\.mp4"/);
    for (const attribute of ['autoplay', 'muted', 'loop', 'playsinline', 'preload="auto"'])
        assert.match(loading, new RegExp(attribute));
    assert.match(styles, /\.fitting-loading-media video[\s\S]*?object-fit: contain/);
    assert.match(processing, /setTimeout\(poll, 2500\)/);
    assert.match(processing, /latest\.value\.status === 'COMPLETED'/);
    assert.doesNotMatch(processing, /@ended|duration.*router/);
});
