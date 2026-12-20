<script setup>
import { computed, onUnmounted, ref } from 'vue';

import { api, isMock } from '../api/index.js';
import { getPhotoSample, getSampleModel } from '../api/photo-domain.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
import AccountLayout from '../components/AccountLayout.vue';

const shop = useShop();
const file = ref(null);
const preview = ref('');
const consent = ref(false);
const error = ref('');
const busy = ref(false);
const failedSampleSrc = ref('');
const sampleModel = computed(() =>
    getPhotoSample({
        profile: shop.profile,
        photo: shop.photo,
        photoUrl: shop.photoUrl,
        preview: preview.value,
    }),
);

function pick(event) {
    const selected = event.target.files?.[0];
    if (!selected) return;

    if (preview.value) URL.revokeObjectURL(preview.value);
    preview.value = '';
    file.value = null;

    if (
        !['image/jpeg', 'image/png', 'image/webp'].includes(selected.type) ||
        selected.size > 10 * 1024 * 1024
    ) {
        error.value = 'JPG, PNG, WEBP 10MB 이하만 가능합니다.';
        return;
    }

    file.value = selected;
    preview.value = URL.createObjectURL(selected);
    error.value = '';
}

async function refreshPhoto() {
    if (shop.photoUrl.startsWith('blob:')) URL.revokeObjectURL(shop.photoUrl);
    if (isMock) {
        shop.photoUrl = shop.photo?.imageUrl || '';
        return;
    }

    const blob = await api.photoContent();
    shop.photoUrl = URL.createObjectURL(blob);
}

async function uploadPhoto(selectedFile) {
    shop.photo = await api.uploadPhoto(selectedFile);
    await refreshPhoto();
}

async function upload() {
    if (!file.value || busy.value) return;
    busy.value = true;
    error.value = '';

    try {
        await uploadPhoto(file.value);
        file.value = null;
        if (preview.value) URL.revokeObjectURL(preview.value);
        preview.value = '';
        consent.value = false;
    } catch (uploadError) {
        error.value = uploadError.message;
    } finally {
        busy.value = false;
    }
}

async function sample() {
    busy.value = true;
    error.value = '';

    try {
        const model = getSampleModel(shop.profile);
        const response = await fetch(model?.src || '/images/model.jpg');
        if (!response.ok) throw new Error('샘플 이미지를 찾을 수 없습니다.');
        const blob = await response.blob();
        const type = model ? 'image/png' : 'image/jpeg';
        if (blob.type !== type) throw new Error('샘플 이미지를 불러올 수 없습니다.');
        await uploadPhoto(
            new File([blob], model?.filename || 'sample-model.jpg', {
                type,
            }),
        );
    } catch (uploadError) {
        error.value = uploadError.message;
    } finally {
        busy.value = false;
    }
}

async function remove() {
    if (!confirm('현재 전신사진을 삭제할까요?')) return;

    try {
        await api.deletePhoto();
        shop.photo = null;
        if (shop.photoUrl.startsWith('blob:')) URL.revokeObjectURL(shop.photoUrl);
        shop.photoUrl = '';
    } catch (deleteError) {
        error.value = deleteError.message;
    }
}

onUnmounted(() => {
    if (preview.value) URL.revokeObjectURL(preview.value);
});
</script>

<template>
    <PageHead
        eyebrow="YOUR ORIGINAL PHOTO"
        title="Full body photo"
        subtitle="가상피팅에 사용할 전신사진을 등록하세요."
    />
    <AccountLayout>
        <div class="aa-photo-layout">
            <div class="aa-photo-preview">
                <div class="photo-frame">
                    <img
                        v-if="preview || shop.photoUrl"
                        :src="preview || shop.photoUrl"
                        alt="전신사진 미리보기"
                    />
                    <img
                        v-else-if="sampleModel && failedSampleSrc !== sampleModel.src"
                        :key="sampleModel.src"
                        :src="sampleModel.src"
                        :alt="`${sampleModel.label} 체형 샘플 모델`"
                        @error="failedSampleSrc = sampleModel.src"
                    />
                    <div v-else class="muted">
                        {{
                            shop.photo
                                ? '사진을 불러올 수 없습니다.'
                                : sampleModel
                                  ? '샘플 이미지를 불러올 수 없습니다.'
                                  : '등록된 사진이 없습니다.'
                        }}
                    </div>
                </div>
                <div class="row between aa-photo-footer">
                    <span class="small muted">{{
                        file?.name ||
                        shop.photo?.originalFilename ||
                        (sampleModel ? `${sampleModel.label} 체형 샘플 모델` : 'ORIGINAL PHOTO')
                    }}</span>
                    <button v-if="shop.photo" class="text-button" @click="remove">삭제</button>
                </div>
            </div>

            <section class="aa-photo-guide">
                <p class="eyebrow">PHOTO GUIDE</p>
                <h2>Stand naturally.</h2>
                <ul class="aa-photo-tips">
                    <li>정면에서 촬영한 전신사진</li>
                    <li>머리부터 발끝까지 보이는 사진</li>
                    <li>밝고 단순한 배경의 사진</li>
                </ul>
                <label class="aa-upload-zone">
                    <span>＋ 사진 선택</span>
                    <span class="help">JPG / PNG / WEBP · 최대 10MB</span>
                    <input type="file" accept="image/jpeg,image/png,image/webp" @change="pick" />
                </label>
                <p v-if="file" class="small">{{ file.name }}</p>
                <label class="check-row aa-consent">
                    <input v-model="consent" type="checkbox" />
                    가상피팅 목적의 사진 사용에 동의합니다.
                </label>
                <p v-if="isMock" class="help">
                    개발 모드에서는 사진 원본을 서버나 브라우저 영구 저장소에 저장하지 않습니다.
                    새로고침하면 원본을 다시 선택해야 합니다.
                </p>
                <p v-if="error" class="error-text">{{ error }}</p>
                <button
                    class="btn btn-primary btn-wide"
                    :disabled="!file || !consent || busy"
                    @click="upload"
                >
                    {{ busy ? '등록 중' : '사진 등록 / 변경' }}
                </button>
                <button v-if="isMock" class="btn btn-wide" :disabled="busy" @click="sample">
                    샘플 사진으로 체험
                </button>
                <RouterLink v-if="isMock" class="btn btn-wide" to="/fitting">
                    피팅룸으로 이동
                </RouterLink>
            </section>
        </div>
    </AccountLayout>
</template>
