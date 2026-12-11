<script setup>
import { ref, computed, reactive } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useShop } from '../store.js';
import { usePreview } from '../previewStore.js';
import { cartTotal } from '../api/preview-domain.js';
import PageHead from '../components/PageHead.vue';
const s = useShop(),
    p = usePreview(),
    route = useRoute(),
    router = useRouter(),
    data = p.ensure(),
    page = computed(() => route.path),
    total = computed(() => cartTotal(data.cart)),
    selected = computed(() => data.cart.filter((x) => x.checked)),
    form = reactive({
        recipient: s.member.name || s.member.nickname,
        phone: s.member.phone || '',
        address: '',
        memo: '',
    }),
    accepted = ref(false),
    outcome = ref('success'),
    busy = ref(false),
    error = ref(''),
    order = computed(() =>
        data.orders.find((x) => String(x.id) === String(route.params.id || route.query.id)),
    ),
    money = (n) => Number(n).toLocaleString('ko-KR') + '원';
function quantity(line, delta) {
    line.qty = Math.max(1, Math.min(line.stockQuantity, line.qty + delta));
}
function remove(id) {
    data.cart = data.cart.filter((x) => x.productId !== id);
}
async function pay() {
    if (busy.value || !accepted.value || !selected.value.length) return;
    for (const x of selected.value) {
        const live = s.products.find((y) => y.productId === x.productId);
        if (!live || live.stockQuantity < x.qty || live.price !== x.price) {
            error.value = '상품 가격 또는 재고가 변경되었습니다. 장바구니를 확인하세요.';
            return;
        }
    }
    const owner = s.member.memberId;
    busy.value = true;
    await router.push('/payment-processing');
    await new Promise((r) => setTimeout(r, 900));
    if (router.currentRoute.value.path !== '/payment-processing' || s.member?.memberId !== owner)
        return;
    if (outcome.value === 'failure') {
        router.replace('/payment-failure');
        return;
    }
    const items = selected.value.map((x) => ({ ...x }));
    const id = Date.now();
    data.orders.unshift({
        id,
        items,
        amount: cartTotal(items),
        status: '접수',
        ...form,
        createdAt: new Date().toISOString(),
    });
    data.cart = data.cart.filter((x) => !x.checked);
    router.replace({ path: '/payment-success', query: { id } });
}
</script>
<template>
    <p class="notice">
        후속 MVP 화면 검증용 · 실제 결제/배송/재고 차감 없음 · 새로고침 시 초기화됩니다.
    </p>
    <template v-if="page === '/cart'"
        ><PageHead eyebrow="YOUR BAG" title="Shopping bag." subtitle="선택한 상품을 확인하세요." />
        <div v-if="data.cart.length" class="c-commerce-grid">
            <section>
                <div class="c-list-toolbar">
                    <label class="check-row"
                        ><input
                            type="checkbox"
                            :checked="data.cart.every((x) => x.checked)"
                            @change="
                                (e) => data.cart.forEach((x) => (x.checked = e.target.checked))
                            "
                        />전체 선택</label
                    ><button
                        class="text-button"
                        @click="data.cart = data.cart.filter((x) => !x.checked)"
                    >
                        선택 삭제
                    </button>
                </div>
                <article v-for="x in data.cart" :key="x.productId" class="c-cart-row">
                    <input
                        type="checkbox"
                        v-model="x.checked"
                        :aria-label="x.productName + ' 선택'"
                    /><RouterLink class="c-cart-image" :to="'/products/' + x.productId"
                        ><img :src="x.imageUrl" :alt="x.productName"
                    /></RouterLink>
                    <div class="c-cart-info">
                        <h3>{{ x.productName }}</h3>
                        <p>{{ money(x.price) }}</p>
                        <div class="quantity">
                            <button @click="quantity(x, -1)">−</button><span>{{ x.qty }}</span
                            ><button @click="quantity(x, 1)">＋</button>
                        </div>
                    </div>
                    <div class="c-cart-price">
                        <strong>{{ money(x.price * x.qty) }}</strong><button
                            class="icon-btn"
                            @click="remove(x.productId)"
                        >
                            ×
                        </button>
                    </div>
                </article>
            </section>
            <aside class="summary-panel c-sticky-summary">
                <h2>Order summary</h2>
                <div class="total-row final">
                    <span>결제 예정 금액</span><strong>{{ money(total) }}</strong>
                </div>
                <RouterLink v-if="selected.length" class="btn btn-primary btn-wide" to="/checkout"
                    >주문하기</RouterLink
                ><button v-else class="btn btn-wide" disabled>상품을 선택하세요</button>
            </aside>
        </div>
        <div v-else class="empty-state">
            <h2>장바구니가 비어 있어요.</h2>
            <RouterLink class="btn" to="/products">상품 둘러보기</RouterLink>
        </div></template
    ><template v-else-if="page === '/checkout'"
        ><PageHead eyebrow="CHECKOUT" title="Place your order." />
        <form v-if="selected.length" class="c-commerce-grid" @submit.prevent="pay">
            <section class="form-stack">
                <h2>배송 정보 (테스트용)</h2>
                <label class="field">받는 분<input v-model="form.recipient" required /></label
                ><label class="field">연락처<input v-model="form.phone" required /></label
                ><label class="field">주소<input v-model="form.address" required /></label
                ><label class="field">배송 요청사항<textarea v-model="form.memo" /></label>
                <h2>주문 상품</h2>
                <div v-for="x in selected" :key="x.productId" class="c-snapshot-line">
                    <img :src="x.imageUrl" :alt="x.productName" />
                    <div>{{ x.productName }} × {{ x.qty }}</div>
                    <strong>{{ money(x.price * x.qty) }}</strong>
                </div>
            </section>
            <aside class="summary-panel">
                <h2>Payment</h2>
                <div class="total-row final">
                    <strong>{{ money(total) }}</strong>
                </div>
                <label class="field"
                    >모의 결제 상태<select v-model="outcome">
                        <option value="success">성공</option>
                        <option value="failure">실패</option>
                    </select></label
                ><label class="check-row"
                    ><input type="checkbox" v-model="accepted" />테스트 주문에 동의합니다.</label
                >
                <p class="error-text">{{ error }}</p>
                <button class="btn btn-primary btn-wide" :disabled="!accepted || busy">
                    테스트 결제하기
                </button>
            </aside>
        </form>
        <div v-else class="empty-state">
            <RouterLink to="/cart">장바구니로 돌아가기</RouterLink>
        </div></template
    ><template v-else-if="page === '/payment-processing'"
        ><div class="c-payment-center">
            <span class="spinner" />
            <h2>테스트 결제 진행 중</h2>
            <p>실제 결제가 아닙니다.</p>
            <RouterLink class="btn" to="/cart">장바구니 확인</RouterLink>
        </div></template
    ><template v-else-if="page === '/payment-success' || page === '/payment-failure'"
        ><div class="c-payment-center">
            <h2>
                {{
                    page.endsWith('success') && order
                        ? '테스트 결제 완료'
                        : page.endsWith('failure')
                          ? '테스트 결제 실패'
                          : '주문 정보 없음'
                }}
            </h2>
            <p v-if="order">주문 번호 {{ order.id }} · {{ money(order.amount) }}</p>
            <RouterLink
                class="btn btn-primary"
                :to="page.endsWith('failure') ? '/checkout' : '/orders'"
                >{{ page.endsWith('failure') ? '다시 시도' : '주문 내역' }}</RouterLink
            >
        </div></template
    ><template v-else
        ><PageHead
            eyebrow="MY ORDERS"
            :title="route.params.id ? 'Order detail.' : 'Order history.'"
        /><template v-if="route.params.id && order"
            ><div class="c-order-detail-status">
                <h2>{{ order.status }}</h2>
                <span>{{ order.id }}</span>
            </div>
            <div v-for="x in order.items" :key="x.productId" class="c-snapshot-line">
                <img :src="x.imageUrl" :alt="x.productName" />
                <div>{{ x.productName }} × {{ x.qty }}</div>
                <strong>{{ money(x.price * x.qty) }}</strong>
            </div>
            <section class="panel">
                <h3>배송 정보</h3>
                <p>{{ order.recipient }} · {{ order.phone }}</p>
                <p>{{ order.address }}</p>
                <p>{{ order.memo }}</p>
                <strong>{{ money(order.amount) }}</strong>
                <div class="button-row">
                    <button
                        v-if="order.status === '접수'"
                        class="btn"
                        @click="order.status = '취소 검토 요청'"
                    >
                        주문 취소 요청</button
                    ><RouterLink class="btn" to="/orders">목록</RouterLink>
                </div>
            </section></template
        ><template v-else
            ><article v-for="o in data.orders" :key="o.id" class="c-order-card">
                <div class="c-order-card-top">
                    <strong>{{ o.id }}</strong><span>{{ o.status }}</span
                    ><RouterLink :to="'/orders/' + o.id">상세 보기 →</RouterLink>
                </div>
                <div v-for="x in o.items" :key="x.productId" class="c-snapshot-line">
                    <img :src="x.imageUrl" :alt="x.productName" />
                    <div>{{ x.productName }} × {{ x.qty }}</div>
                </div>
                <div class="c-order-card-bottom">
                    <span>주문 금액</span><strong>{{ money(o.amount) }}</strong>
                </div>
            </article>
            <div v-if="!data.orders.length" class="empty-state">
                주문 내역이 없습니다.
            </div></template
        ></template
    >
</template>
