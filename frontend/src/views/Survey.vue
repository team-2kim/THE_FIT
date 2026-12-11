<script setup>
import { reactive, ref } from 'vue';
import { useRouter } from 'vue-router';

import { api } from '../api/index.js';
import { useShop } from '../store.js';
import questions from '../mocks/questions.js';
import PageHead from '../components/PageHead.vue';

const shop = useShop();
const router = useRouter();
const step = ref(0);
const answers = reactive({ ...shop.profile?.surveyAnswers });
const busy = ref(false);
const error = ref('');

async function next() {
    if (!answers[questions[step.value].id]) return;

    if (step.value < questions.length - 1) {
        step.value++;
        return;
    }

    busy.value = true;
    error.value = '';
    let surveySaved = false;

    try {
        shop.profile = await api.submitSurvey({ ...answers });
        surveySaved = true;
        shop.profile = await api.analyze();
        await router.push('/profile');
    } catch (requestError) {
        error.value = requestError.message;
        if (surveySaved) await router.push('/profile');
    } finally {
        busy.value = false;
    }
}
</script>

<template>
    <PageHead
        eyebrow="YOUR PERSONAL PROFILE"
        title="Find your body type"
        subtitle="7가지 질문을 통해 나의 체형을 알아보세요."
    />

    <div class="aa-survey-layout">
        <aside class="aa-survey-aside">
            <p class="eyebrow">SELF-REPORTED PROFILE</p>
            <h2>Every body.<br />Every style.</h2>
            <p>체형은 하나의 정답으로 정의되지 않으니까.</p>
            <hr class="divider" />
            <p class="small muted">설문 기반 분석이며 신체 측정이나 의학적 진단이 아닙니다.</p>
        </aside>

        <section class="aa-survey-content">
            <div class="row between small muted">
                <span>QUESTION {{ step + 1 }}</span>
                <span>{{ Object.keys(answers).length }} / 7</span>
            </div>
            <progress class="aa-survey-progress" :value="step + 1" :max="questions.length" />

            <fieldset class="aa-question">
                <legend>{{ questions[step].title }}</legend>
                <p class="help">{{ questions[step].help }}</p>
                <div class="aa-choice-list">
                    <label
                        v-for="option in questions[step].options"
                        :key="option.value"
                        class="aa-choice"
                        :class="{
                            'is-selected': answers[questions[step].id] === option.value,
                        }"
                    >
                        <input
                            v-model="answers[questions[step].id]"
                            type="radio"
                            :name="questions[step].id"
                            :value="option.value"
                        />
                        {{ option.label }}
                    </label>
                </div>
            </fieldset>

            <div class="row between aa-survey-actions">
                <button class="btn" :disabled="step === 0 || busy" @click="step--">이전</button>
                <button
                    class="btn btn-primary"
                    :disabled="!answers[questions[step].id] || busy"
                    @click="next"
                >
                    {{ busy ? '제출 중' : step === 6 ? '분석 요청' : '다음' }}
                </button>
            </div>
            <p v-if="error" class="error-text">{{ error }}</p>
        </section>
    </div>
</template>
