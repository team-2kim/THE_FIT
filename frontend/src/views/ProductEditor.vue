<script setup>
import { reactive, ref, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useShop } from '../store.js';
import { api } from '../api/index.js';
import PageHead from '../components/PageHead.vue';
const s = useShop(),
    route = useRoute(),
    r = useRouter(),
    form = reactive({
        productName: '',
        categoryId: null,
        styleId: null,
        price: 0,
        stockQuantity: 0,
        imageUrl: '',
        description: '',
        fit: '',
        length: '',
        neckline: '',
        material: '',
        status: 'ON_SALE',
    }),
    error = ref(''),
    busy = ref(false),
    ready = ref(false);
onMounted(async () => {
    try {
        if (route.params.id) {
            const p = (await api.adminProducts()).find(
                (p) => p.productId === Number(route.params.id),
            );
            if (!p) throw Error('상품을 찾을 수 없습니다.');
            Object.assign(form, p);
        }
        ready.value = true;
    } catch (e) {
        error.value = e.message;
    }
});
async function save() {
    busy.value = true;
    try {
        await api.saveProduct({ ...form });
        await s.refreshProducts();
        r.push('/admin');
    } catch (e) {
        error.value = e.message;
    } finally {
        busy.value = false;
    }
}
</script>
<template>
    <PageHead eyebrow="PRODUCT EDITOR" :title="route.params.id ? 'Edit product' : 'New product'" />
    <p class="error-text">{{ error }}</p>
    <form v-if="ready" class="c-product-editor" @submit.prevent="save">
        <section class="c-product-media">
            <h2>상품 이미지</h2>
            <div class="c-product-image-preview">
                <img v-if="form.imageUrl" :src="form.imageUrl" alt="미리보기" /><span
                    v-else
                    class="muted"
                    >IMAGE PREVIEW</span
                >
            </div>
            <label class="field"
                >이미지 URL *<input
                    v-model.trim="form.imageUrl"
                    maxlength="2048"
                    required
                    placeholder="https://..."
            /></label>
        </section>
        <section class="c-product-fields form-stack">
            <label class="field"
                >상품명 *<input v-model.trim="form.productName" maxlength="255" required
            /></label>
            <div class="form-grid">
                <label class="field"
                    >카테고리 *<select v-model="form.categoryId" required>
                        <option :value="null" disabled>선택</option>
                        <option v-for="c in s.categories" :key="c.categoryId" :value="c.categoryId">
                            {{ c.categoryName }}
                        </option>
                    </select></label
                ><label class="field"
                    >스타일 *<select v-model="form.styleId" required>
                        <option :value="null" disabled>선택</option>
                        <option v-for="st in s.styles" :key="st.styleId" :value="st.styleId">
                            {{ st.styleName }}
                        </option>
                    </select></label
                ><label class="field"
                    >가격 (원) *<input
                        type="number"
                        v-model.number="form.price"
                        min="0"
                        step="1"
                        required /></label
                ><label class="field"
                    >재고 *<input
                        type="number"
                        v-model.number="form.stockQuantity"
                        min="0"
                        step="1"
                        required /></label
                ><label
                    v-for="[l, k, max] in [
                        ['핏', 'fit', 50],
                        ['기장', 'length', 50],
                        ['넥라인', 'neckline', 50],
                        ['소재', 'material', 255],
                    ]"
                    :key="k"
                    class="field"
                    >{{ l }}<input v-model="form[k]" :maxlength="max"
                /></label>
            </div>
            <label class="field">상품 설명<textarea v-model="form.description" /></label
            ><label class="field"
                >판매 상태<select v-model="form.status">
                    <option value="ON_SALE">판매 중</option>
                    <option value="OFF_SALE">판매 중단</option>
                </select></label
            >
            <div class="c-editor-actions">
                <RouterLink class="btn" to="/admin">취소</RouterLink
                ><button class="btn btn-primary" :disabled="busy">저장</button>
            </div>
        </section>
    </form>
</template>
