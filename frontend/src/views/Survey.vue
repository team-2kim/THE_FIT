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
const answers = reactive(
    shop.profile?.surveyVersion === 2 ? { ...shop.profile.surveyAnswers } : {},
);
const busy = ref(false);
function toggleUnknown(questionId, checked) {
    if (checked) {
        answers[questionId] = 'UNKNOWN';
    } else {
        delete answers[questionId];
    }
}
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
        subtitle="14개 문항으로 나의 체형을 알아보세요."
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
                <span>{{ Object.keys(answers).length }} / {{ questions.length }}</span>
            </div>
            <progress class="aa-survey-progress" :value="step + 1" :max="questions.length" />

            <fieldset class="aa-question">
                <legend>{{ questions[step].title }}</legend>
                <div class="aa-choice-list">
                    <label
                        v-for="option in questions[step].options.filter(
                            ({ value }) => value !== 'UNKNOWN',
                        )"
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
                <label class="aa-choice-unknown">
                    <input
                        type="checkbox"
                        :checked="answers[questions[step].id] === 'UNKNOWN'"
                        @change="toggleUnknown(questions[step].id, $event.target.checked)"
                    />
                    {{ questions[step].options.find(({ value }) => value === 'UNKNOWN').label }}
                </label>
            </fieldset>

            <div class="row between aa-survey-actions">
                <button class="btn" :disabled="step === 0 || busy" @click="step--">이전</button>
                <button
                    class="btn btn-primary"
                    :disabled="!answers[questions[step].id] || busy"
                    @click="next"
                >
                    {{ busy ? '제출 중' : step === questions.length - 1 ? '분석 요청' : '다음' }}
                </button>
            </div>
            <p v-if="error" class="error-text">{{ error }}</p>
        </section>
    </div>
</template>

<style scoped>
.aa-choice-unknown {
    display: flex;
    align-items: center;
    gap: 0.75rem;
    margin-top: 1.25rem;
    padding: 1rem 0;
    border-top: 1px solid #ddd;
    cursor: pointer;
}
</style>
