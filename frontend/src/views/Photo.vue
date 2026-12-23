<script setup>
import { computed, onUnmounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { api, isMock } from '../api/index.js';
import { getPhotoSample, getSampleModel } from '../api/photo-domain.js';
import { useShop } from '../store.js';
import PageHead from '../components/PageHead.vue';
import AccountLayout from '../components/AccountLayout.vue';
import ActionModal from '../components/ActionModal.vue';
import ToastNotice from '../components/ToastNotice.vue';

const shop = useShop();
const router = useRouter();
const file = ref(null);
const fileInput = ref(null);
const preview = ref('');
const consent = ref(false);
const error = ref('');
const busy = ref(false);
const failedSampleSrc = ref('');
const deleteConfirmOpen = ref(false);
const deleteBusy = ref(false);
const deleteError = ref('');
const completed = ref(false);
const photoWasChanged = ref(false);
const toastMessage = ref('');
const toastKey = ref(0);
const sampleModel = computed(() =>
    getPhotoSample({
        profile: shop.profile,
        photo: shop.photo,
        photoUrl: shop.photoUrl,
        preview: preview.value,
    }),
);

function clearSelection() {
    if (preview.value) URL.revokeObjectURL(preview.value);
    preview.value = '';
    file.value = null;
    error.value = '';
    if (fileInput.value) fileInput.value.value = '';
}

function pick(event) {
    const selected = event.target.files?.[0];
    if (!selected) return;

    clearSelection();
    if (
        !['image/jpeg', 'image/png', 'image/webp'].includes(selected.type) ||
        selected.size > 10 * 1024 * 1024
    ) {
        error.value = 'JPG, PNG, WEBP 10MB 이하만 가능합니다.';
        return;
    }

    file.value = selected;
    preview.value = URL.createObjectURL(selected);
}

async function uploadPhoto(selectedFile) {
    const ownerId = shop.member?.memberId;
    const uploadedPhoto = await api.uploadPhoto(selectedFile);
    if (shop.member?.memberId !== ownerId) {
        throw new Error(
            '회원 정보가 변경되어 사진 상태를 갱신하지 못했습니다. 다시 확인해 주세요.',
        );
    }

    const nextUrl = URL.createObjectURL(selectedFile);
    if (shop.photoUrl.startsWith('blob:')) URL.revokeObjectURL(shop.photoUrl);
    shop.photo = uploadedPhoto;
    shop.photoUrl = nextUrl;
}

async function upload() {
    if (!file.value || busy.value) return;
    busy.value = true;
    error.value = '';
    photoWasChanged.value = Boolean(shop.photo);

    try {
        await uploadPhoto(file.value);
        clearSelection();
        consent.value = false;
        completed.value = true;
    } catch (uploadError) {
        error.value = uploadError.message || '사진을 등록하지 못했습니다. 다시 시도해 주세요.';
    } finally {
        busy.value = false;
    }
}

async function sample() {
    if (busy.value) return;
    busy.value = true;
    error.value = '';
    photoWasChanged.value = Boolean(shop.photo);

    try {
        const model = getSampleModel(shop.profile);
        const response = await fetch(model?.src || '/images/model.jpg');
        if (!response.ok) throw new Error('샘플 이미지를 찾을 수 없습니다.');
        const blob = await response.blob();
        const type = model ? 'image/png' : 'image/jpeg';
        if (blob.type !== type) throw new Error('샘플 이미지를 불러올 수 없습니다.');
        const selectedFile = new File([blob], model?.filename || 'sample-model.jpg', { type });
        await uploadPhoto(selectedFile);
        clearSelection();
        consent.value = false;
        completed.value = true;
    } catch (uploadError) {
        error.value = uploadError.message || '샘플 사진을 등록하지 못했습니다.';
    } finally {
        busy.value = false;
    }
}

async function remove() {
    if (!shop.photo || deleteBusy.value) return;
    deleteBusy.value = true;
    deleteError.value = '';
    try {
        try {
            await api.deletePhoto();
        } catch (deleteErrorResponse) {
            // The active-photo delete is safe to reconcile by reading the active photo again.
            // A missing active photo confirms that a response-lost delete already completed.
            let deletionConfirmed = false;
            try {
                const activePhoto = await api.photo();
                deletionConfirmed = !activePhoto || activePhoto.isActive === false;
            } catch (lookupError) {
                deletionConfirmed = lookupError.status === 404;
            }
            if (!deletionConfirmed) throw deleteErrorResponse;
        }
        shop.photo = null;
        if (shop.photoUrl.startsWith('blob:')) URL.revokeObjectURL(shop.photoUrl);
        shop.photoUrl = '';
        clearSelection();
        consent.value = false;
        deleteConfirmOpen.value = false;
        toastMessage.value = '등록한 전신사진을 삭제했어요. 기본 화면으로 복원했습니다.';
        toastKey.value += 1;
    } catch (deleteErrorResponse) {
        deleteError.value =
            deleteErrorResponse.message || '전신사진을 삭제하지 못했습니다. 다시 시도해 주세요.';
    } finally {
        deleteBusy.value = false;
    }
}

function goToMyPage() {
    completed.value = false;
    void router.replace('/mypage');
}

function closeDeleteConfirmation() {
    if (deleteBusy.value) return;
    deleteConfirmOpen.value = false;
    deleteError.value = '';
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
                    <span class="small muted">
                        {{
                            file?.name ||
                            shop.photo?.originalFilename ||
                            (sampleModel ? `${sampleModel.label} 체형 샘플 모델` : 'ORIGINAL PHOTO')
                        }}
                    </span>
                    <button
                        v-if="preview"
                        class="text-button"
                        type="button"
                        :disabled="busy"
                        @click="clearSelection"
                    >
                        선택 취소
                    </button>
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
                <label class="aa-upload-zone" :aria-disabled="busy">
                    <span>＋ 사진 선택</span>
                    <span class="help">JPG / PNG / WEBP · 최대 10MB</span>
                    <input
                        ref="fileInput"
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        :disabled="busy"
                        @change="pick"
                    />
                </label>
                <p v-if="file" class="small">{{ file.name }}</p>
                <label class="check-row aa-consent">
                    <input v-model="consent" type="checkbox" :disabled="busy" />
                    가상피팅 목적의 사진 사용에 동의합니다.
                </label>
                <p v-if="isMock" class="help">
                    개발 모드에서는 사진 원본을 서버나 브라우저 영구 저장소에 저장하지 않습니다.
                    새로고침하면 원본을 다시 선택해야 합니다.
                </p>
                <p v-if="error" class="error-text" role="alert">{{ error }}</p>
                <div class="aa-photo-actions">
                    <button
                        class="btn btn-primary"
                        type="button"
                        :disabled="!file || !consent || busy"
                        @click="upload"
                    >
                        {{ busy ? '등록 중…' : shop.photo ? '사진 변경' : '사진 등록' }}
                    </button>
                    <button
                        v-if="shop.photo"
                        class="btn aa-photo-delete-button"
                        type="button"
                        :disabled="busy || deleteBusy"
                        @click="
                            deleteError = '';
                            deleteConfirmOpen = true;
                        "
                    >
                        <svg viewBox="0 0 20 20" aria-hidden="true">
                            <path
                                d="M3.5 5.5h13M7 5.5V3.8h6v1.7m-8 0 .7 11h8.6l.7-11M8 8v5.5m4-5.5v5.5"
                            />
                        </svg>
                        사진 삭제
                    </button>
                </div>
                <button v-if="isMock" class="btn btn-wide" :disabled="busy" @click="sample">
                    샘플 사진으로 체험
                </button>
            </section>
        </div>
    </AccountLayout>

    <ActionModal
        :open="completed"
        eyebrow="PHOTO UPDATED"
        :title="
            photoWasChanged ? '전신사진 변경이 완료되었습니다.' : '전신사진 등록이 완료되었습니다.'
        "
        :description="
            photoWasChanged
                ? '새로운 사진으로 가상피팅을 시작해 보세요.'
                : '이제 나만의 가상피팅을 시작할 수 있어요.'
        "
        :show-cancel="false"
        variant="success"
        @close="goToMyPage"
        @confirm="goToMyPage"
    />
    <ActionModal
        :open="deleteConfirmOpen"
        eyebrow="ORIGINAL PHOTO"
        title="등록한 전신사진을 삭제할까요?"
        description="전신사진을 삭제하면 가상피팅을 이용하기 위해 새로운 사진을 등록해야 해요. 기존 가상피팅 결과와 저장한 착장은 그대로 유지돼요."
        confirm-label="사진 삭제"
        initial-focus="cancel"
        :busy="deleteBusy"
        :error="deleteError"
        @close="closeDeleteConfirmation"
        @confirm="remove"
    />
    <ToastNotice v-if="toastMessage" :key="toastKey" :message="toastMessage" />
</template>
