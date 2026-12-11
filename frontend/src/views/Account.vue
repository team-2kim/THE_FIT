<script setup>
import { reactive, ref, computed } from 'vue';
import { useShop } from '../store.js';
import { useRoute, useRouter } from 'vue-router';
import { api, isMock } from '../api/index.js';
import { usePreview } from '../previewStore.js';
import PageHead from '../components/PageHead.vue';

const s = useShop();
const route = useRoute();
const r = useRouter();
const preview = usePreview();

const form = reactive({
    nickname: s.member?.nickname || '',
    name: s.member?.name || '',
    phone: s.member?.phone || '',
});

const passwords = reactive({
    currentPassword: '',
    newPassword: '',
    confirmPassword: '',
});

const withdrawPassword = ref('');
const confirmed = ref(false);
const busy = ref(false);
const error = ref('');

const edit = computed(() => route.path.endsWith('/edit'));

const withdraw = computed(() => route.path.endsWith('/withdraw'));

async function submit() {
    if (busy.value) return;

    busy.value = true;
    error.value = '';

    try {
        if (withdraw.value) {
            if (!confirmed.value) return;

            const id = s.member.memberId;

            await api.withdraw(withdrawPassword.value);

            preview.clearMember(id);

            s.clear();

            await r.replace('/withdraw-done');
        } else {
            s.member = await api.updateMe({
                ...form,
            });

            await r.push('/mypage');
        }
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
        withdrawPassword.value = '';
    }
}

async function changePassword() {
    if (busy.value) return;

    error.value = '';

    if (passwords.newPassword !== passwords.confirmPassword) {
        error.value = '새 비밀번호가 일치하지 않습니다.';
        return;
    }

    busy.value = true;

    try {
        await api.changePassword({
            currentPassword: passwords.currentPassword,
            newPassword: passwords.newPassword,
        });

        s.clear();

        await r.replace('/login');
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
        passwords.currentPassword = '';
        passwords.newPassword = '';
        passwords.confirmPassword = '';
    }
}
</script>

<template>
    <PageHead eyebrow="MY ACCOUNT" title="My page" />

    <div v-if="s.member" class="account-layout">
        <aside class="account-sidebar">
            <div class="sidebar-user">
                <span class="avatar">
                    {{ s.member.nickname.slice(0, 1) }}
                </span>
                <strong>{{ s.member.nickname }}</strong>
            </div>

            <nav>
                <RouterLink class="side-link" to="/mypage"> 마이페이지 </RouterLink>

                <RouterLink class="side-link" to="/mypage/edit"> 회원정보 수정 </RouterLink>

                <RouterLink class="side-link" to="/profile"> 체형 프로필 </RouterLink>

                <RouterLink class="side-link" to="/photo"> 전신사진 </RouterLink>

                <RouterLink v-if="isMock" class="side-link" to="/orders"> 주문 내역 </RouterLink>

                <RouterLink v-if="isMock" class="side-link" to="/fitting/closet">
                    착장 보관함
                </RouterLink>

                <RouterLink v-if="isMock" class="side-link" to="/wishlist"> 찜 상품 </RouterLink>

                <RouterLink class="side-link" to="/mypage/withdraw"> 회원탈퇴 </RouterLink>
            </nav>
        </aside>

        <section class="account-main">
            <template v-if="edit">
                <form class="panel form-stack" @submit.prevent="submit">
                    <h2>회원정보 수정</h2>

                    <label class="field">
                        이메일
                        <input :value="s.member.email" disabled />
                    </label>

                    <label class="field">
                        닉네임
                        <input v-model.trim="form.nickname" maxlength="20" required />
                    </label>

                    <label class="field">
                        이름
                        <input v-model="form.name" maxlength="50" />
                    </label>

                    <label class="field">
                        연락처
                        <input v-model="form.phone" maxlength="20" />
                    </label>

                    <button class="btn btn-primary" :disabled="busy">저장</button>
                </form>

                <form
                    v-if="!isMock"
                    class="panel form-stack section"
                    @submit.prevent="changePassword"
                >
                    <h2>비밀번호 변경</h2>

                    <label class="field">
                        현재 비밀번호
                        <input
                            v-model="passwords.currentPassword"
                            type="password"
                            autocomplete="current-password"
                            required
                        />
                    </label>

                    <label class="field">
                        새 비밀번호
                        <input
                            v-model="passwords.newPassword"
                            type="password"
                            autocomplete="new-password"
                            minlength="8"
                            required
                        />
                    </label>

                    <label class="field">
                        새 비밀번호 확인
                        <input
                            v-model="passwords.confirmPassword"
                            type="password"
                            autocomplete="new-password"
                            required
                        />
                    </label>

                    <p class="help">비밀번호 변경 후 다시 로그인해야 합니다.</p>

                    <button class="btn btn-primary" :disabled="busy">비밀번호 변경</button>
                </form>
            </template>

            <form v-else-if="withdraw" class="panel form-stack" @submit.prevent="submit">
                <h2>회원탈퇴</h2>

                <p>회원탈퇴 후 해당 계정으로 로그인할 수 없습니다.</p>

                <label v-if="!isMock" class="field">
                    현재 비밀번호
                    <input
                        v-model="withdrawPassword"
                        type="password"
                        autocomplete="current-password"
                        required
                    />
                </label>

                <label class="check-row">
                    <input type="checkbox" v-model="confirmed" />
                    회원탈퇴를 확인합니다.
                </label>

                <button class="btn btn-danger" :disabled="!confirmed || busy">탈퇴하기</button>
            </form>

            <template v-else>
                <div class="aa-member-summary">
                    <div class="aa-avatar">
                        {{ s.member.nickname.slice(0, 1) }}
                    </div>

                    <div>
                        <h2>{{ s.member.nickname }} 님</h2>
                        <p class="muted small">
                            {{ s.member.email }}
                        </p>
                    </div>

                    <div v-if="isMock" class="aa-member-stats">
                        <RouterLink v-if="isMock" to="/wishlist">
                            <strong>{{ s.wishlist.length }}</strong>
                            <span>찜 상품</span>
                        </RouterLink>
                    </div>
                </div>

                <div class="aa-mypage-grid">
                    <div class="aa-my-profile">
                        <p class="eyebrow">BODY PROFILE</p>

                        <h2>
                            {{ s.profile?.bodyType || '체형 미분석' }}
                        </h2>

                        <p class="muted">
                            {{ s.profile?.analysisStatus || '설문을 시작해 보세요.' }}
                        </p>

                        <RouterLink class="btn" to="/profile"> 프로필 관리 </RouterLink>
                    </div>

                    <div class="aa-my-photo">
                        <div>
                            <p class="eyebrow">ORIGINAL PHOTO</p>
                            <h2>
                                {{ s.photo ? '사진 등록됨' : '사진 미등록' }}
                            </h2>
                            <RouterLink class="btn" to="/photo"> 사진 관리 </RouterLink>
                        </div>

                        <img v-if="s.photoUrl" :src="s.photoUrl" alt="내 사진" />
                    </div>
                </div>

                <div class="aa-my-links">
                    <RouterLink v-if="isMock" to="/wishlist"> 찜 상품 → </RouterLink>

                    <RouterLink v-if="isMock" to="/fitting"> 피팅룸 → </RouterLink>

                    <RouterLink to="/mypage/edit"> 회원정보 수정 → </RouterLink>
                </div>
            </template>

            <p v-if="error" class="error-text">
                {{ error }}
            </p>
        </section>
    </div>
</template>
