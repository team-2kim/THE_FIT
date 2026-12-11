<script setup>
import { reactive, ref, computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useShop } from '../store.js';
import { isMock } from '../api/index.js';
const s = useShop(),
    route = useRoute(),
    r = useRouter(),
    signup = computed(() => route.path === '/signup'),
    form = reactive({ email: '', password: '', nickname: '', name: '', phone: '' }),
    confirmPassword = ref(''),
    error = ref(''),
    busy = ref(false);
async function submit() {
    error.value = '';
    if (signup.value && form.password !== confirmPassword.value) {
        error.value = '비밀번호가 일치하지 않습니다.';
        return;
    }
    busy.value = true;
    try {
        await s.signIn(
            signup.value ? { ...form } : { email: form.email, password: form.password },
            signup.value,
        );
        const next = route.query.next;
        await r.push(
            signup.value
                ? '/survey'
                : typeof next === 'string' && next.startsWith('/') && !next.startsWith('//')
                  ? next
                  : '/',
        );
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
        form.password = '';
        confirmPassword.value = '';
    }
}
function demo(role) {
    form.email = role === 'ADMIN' ? 'admin@example.com' : 'fit@example.com';
    form.password = 'Demo12345';
    submit();
}
</script>
<template>
    <div class="aa-auth-shell">
        <div class="aa-auth-visual">
            <img src="/images/hero.jpg" alt="패션 화보" />
            <div class="aa-auth-copy">
                <span class="eyebrow">THE PERSONAL FIT EXPERIENCE</span>
                <p>Every body.<br />Every style.</p>
            </div>
        </div>
        <div class="aa-auth-body">
            <div class="aa-auth-inner">
                <p class="eyebrow">{{ signup ? 'JOIN THE FIT' : 'WELCOME BACK' }}</p>
                <h1>{{ signup ? 'Create account' : 'Sign in' }}</h1>
                <p class="subtitle">
                    {{ signup ? '나만의 스타일을 찾는 첫 걸음' : '나만의 피팅룸을 만나보세요.' }}
                </p>
                <form class="form-stack" @submit.prevent="submit">
                    <label class="field"
                        >이메일<input
                            type="email"
                            v-model="form.email"
                            required
                            maxlength="255" /></label
                    ><label class="field"
                        >비밀번호<input
                            type="password"
                            v-model="form.password"
                            required
                            :minlength="signup ? 8 : 1"
                            autocomplete="current-password" /></label
                    ><template v-if="signup"
                        ><label class="field"
                            >비밀번호 확인<input
                                v-model="confirmPassword"
                                type="password"
                                required /></label
                        ><label class="field"
                            >닉네임<input
                                v-model.trim="form.nickname"
                                required
                                maxlength="20" /></label
                        ><label class="field"
                            >이름 (선택)<input v-model="form.name" maxlength="50" /></label
                        ><label class="field"
                            >연락처 (선택)<input v-model="form.phone" maxlength="20" /></label
                    ></template>
                    <p v-if="error" class="error-text">{{ error }}</p>
                    <button class="btn btn-primary btn-wide" :disabled="busy">
                        {{ busy ? '처리 중' : signup ? '회원가입' : '로그인' }}
                    </button>
                </form>
                <div v-if="isMock && !signup" class="section">
                    <p class="help">
                        데모 계정은 실제 인증을 하지 않습니다. 실제 비밀번호를 입력하지 마세요.
                    </p>
                    <div class="button-row">
                        <button class="btn btn-small" @click="demo('USER')">일반 회원 체험</button
                        ><button class="btn btn-small" @click="demo('ADMIN')">관리자 체험</button>
                    </div>
                </div>
                <p v-if="!signup" class="small">
                    <RouterLink v-if="isMock" class="aa-text-link" to="/forgot-password"
                        >비밀번호 찾기</RouterLink
                    >
                </p>
                <p class="aa-auth-bottom">
                    <RouterLink :to="signup ? '/login' : '/signup'">{{
                        signup ? '이미 계정이 있나요? 로그인' : '처음인가요? 회원가입'
                    }}</RouterLink>
                </p>
            </div>
        </div>
    </div>
</template>
