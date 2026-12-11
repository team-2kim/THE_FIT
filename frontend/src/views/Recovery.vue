<script setup>
import { ref, computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
const route = useRoute(),
    router = useRouter(),
    email = ref(''),
    password = ref(''),
    again = ref(''),
    error = ref(''),
    sent = ref(false),
    reset = computed(() => route.path === '/reset-password');
function submit() {
    if (reset.value) {
        if (password.value !== again.value) {
            error.value = '비밀번호가 일치하지 않습니다.';
            return;
        }
        password.value = '';
        again.value = '';
        sent.value = true;
    } else router.push('/reset-password');
}
</script>
<template>
    <div class="aa-auth-shell">
        <div class="aa-auth-visual"><img src="/images/hero.jpg" alt="패션 화보" /></div>
        <div class="aa-auth-body">
            <div class="aa-auth-inner">
                <p class="eyebrow">ACCOUNT RECOVERY</p>
                <h1>A fresh start.</h1>
                <p class="notice">
                    화면 검증용. 이메일 발송 및 실제 비밀번호 변경은 하지 않습니다.
                </p>
                <form v-if="!sent" class="form-stack" @submit.prevent="submit">
                    <label v-if="!reset" class="field"
                        >가입 이메일<input type="email" v-model="email" required /></label
                    ><template v-else
                        ><label class="field"
                            >테스트 비밀번호<input
                                type="password"
                                minlength="8"
                                v-model="password"
                                required /></label
                        ><label class="field"
                            >비밀번호 확인<input type="password" v-model="again" required /></label
                    ></template>
                    <p class="error-text">{{ error }}</p>
                    <button class="btn btn-primary">
                        {{ reset ? '재설정 화면 확인' : '다음 (Mock)' }}
                    </button>
                </form>
                <p v-else>재설정 완료 화면 예시입니다. 계정 비밀번호는 변경되지 않았습니다.</p>
                <RouterLink class="btn btn-wide" to="/login">로그인으로 돌아가기</RouterLink>
            </div>
        </div>
    </div>
</template>
