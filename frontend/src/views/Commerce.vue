<script setup>
import { ref, computed, reactive, watch, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useShop } from '../store.js';
import { usePreview } from '../previewStore.js';
import { cartTotal } from '../api/preview-domain.js';
import {
    cartUnavailableMessage,
    isCartItemPurchasable,
    selectedCartQuantity,
    selectedCartTotal,
} from '../api/cart-domain.js';
import { beginCheckout } from '../api/order-domain.js';
import { isMock } from '../api/index.js';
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

const selectedCartItemIds = ref([]);
const selectionInitialized = ref(false);
const cartOperationError = ref('');
const pendingCartItemIds = ref([]);
const cartActionBusy = ref(false);
const failedImageIds = ref([]);
const cartItems = computed(() => (Array.isArray(s.cart.items) ? s.cart.items : []));
const selectableCartItems = computed(() => cartItems.value.filter(isCartItemPurchasable));
const selectedApiCartItems = computed(() =>
    selectableCartItems.value.filter((item) =>
        selectedCartItemIds.value.includes(String(item.cartItemId)),
    ),
);
const selectedApiTotal = computed(() =>
    selectedCartTotal(cartItems.value, selectedCartItemIds.value),
);
const selectedApiQuantity = computed(() =>
    selectedCartQuantity(cartItems.value, selectedCartItemIds.value),
);
const allSelectableSelected = computed(
    () =>
        selectableCartItems.value.length > 0 &&
        selectableCartItems.value.every((item) =>
            selectedCartItemIds.value.includes(String(item.cartItemId)),
        ),
);

watch(
    () => [s.cartLoaded, s.cart.items],
    ([loaded, items]) => {
        if (!loaded) return;
        const selectableIds = items
            .filter((item) => item.purchasable)
            .map((item) => String(item.cartItemId));
        selectedCartItemIds.value = selectionInitialized.value
            ? selectedCartItemIds.value.filter((id) => selectableIds.includes(id))
            : selectableIds;
        selectionInitialized.value = true;
    },
    { deep: true, immediate: true },
);

onMounted(() => {
    if (!isMock && page.value === '/cart' && !s.cartLoaded && !s.cartLoading) {
        s.loadCart().catch(() => {});
    }
});

function cartErrorMessage(error) {
    const messages = {
        PRODUCT_OFF_SALE: '판매가 중단된 상품입니다.',
        OPTION_INACTIVE: '현재 판매하지 않는 옵션입니다.',
        SOLD_OUT: '품절된 상품입니다.',
        INSUFFICIENT_STOCK: '현재 옵션 재고보다 장바구니 수량이 많습니다.',
        CART_ITEM_NOT_FOUND: '장바구니 항목이 변경되었습니다. 최신 목록을 불러왔습니다.',
        PRODUCT_OPTION_NOT_FOUND: '상품 옵션을 찾을 수 없습니다.',
    };
    return messages[error?.code] || error?.message || '장바구니 요청을 처리하지 못했습니다.';
}

function isPending(cartItemId) {
    return pendingCartItemIds.value.includes(String(cartItemId));
}

function setPending(cartItemId, pending) {
    const id = String(cartItemId);
    pendingCartItemIds.value = pending
        ? [...new Set([...pendingCartItemIds.value, id])]
        : pendingCartItemIds.value.filter((itemId) => itemId !== id);
}

function toggleCartItem(item) {
    if (!item.purchasable) return;
    const id = String(item.cartItemId);
    selectedCartItemIds.value = selectedCartItemIds.value.includes(id)
        ? selectedCartItemIds.value.filter((itemId) => itemId !== id)
        : [...selectedCartItemIds.value, id];
}

function toggleAllPurchasable(event) {
    selectedCartItemIds.value = event.target.checked
        ? selectableCartItems.value.map((item) => String(item.cartItemId))
        : [];
}

function imageFailed(cartItemId) {
    const id = String(cartItemId);
    if (!failedImageIds.value.includes(id)) failedImageIds.value = [...failedImageIds.value, id];
}

async function retryCart() {
    cartOperationError.value = '';
    try {
        await s.loadCart();
    } catch (error) {
        cartOperationError.value = cartErrorMessage(error);
    }
}

async function updateQuantity(item, nextQuantity) {
    if (cartActionBusy.value || isPending(item.cartItemId) || nextQuantity < 1) return;
    if (!item.purchasable && item.unavailableReason !== 'INSUFFICIENT_STOCK') return;
    if (nextQuantity > Number(item.stockQuantity || 0)) return;

    cartOperationError.value = '';
    setPending(item.cartItemId, true);
    try {
        const result = await s.updateCartItem(item.cartItemId, nextQuantity);
        if (!result.cartSynced) {
            cartOperationError.value =
                '수량은 변경됐지만 최신 장바구니 정보를 불러오지 못했습니다.';
        }
    } catch (error) {
        cartOperationError.value = cartErrorMessage(error);
        try {
            await s.loadCart();
        } catch {
            // Keep the mutation error visible and offer a separate retry action.
        }
    } finally {
        setPending(item.cartItemId, false);
    }
}

function decrement(item) {
    const quantity = Number(item.quantity);
    const next =
        item.unavailableReason === 'INSUFFICIENT_STOCK'
            ? Math.min(quantity - 1, Number(item.stockQuantity))
            : quantity - 1;
    updateQuantity(item, next);
}

function increment(item) {
    updateQuantity(item, Number(item.quantity) + 1);
}

async function removeApiCartItem(cartItemId) {
    if (cartActionBusy.value || isPending(cartItemId)) return;
    cartOperationError.value = '';
    setPending(cartItemId, true);
    try {
        const result = await s.removeCartItem(cartItemId);
        if (!result.cartSynced) {
            cartOperationError.value =
                '삭제는 완료됐지만 최신 장바구니 정보를 불러오지 못했습니다.';
        }
    } catch (error) {
        cartOperationError.value = cartErrorMessage(error);
        try {
            await s.loadCart();
        } catch {
            // Keep the mutation error visible and offer a separate retry action.
        }
    } finally {
        setPending(cartItemId, false);
    }
}

async function removeSelectedApiItems() {
    if (cartActionBusy.value || selectedApiCartItems.value.length === 0) return;
    cartActionBusy.value = true;
    cartOperationError.value = '';
    const ids = selectedApiCartItems.value.map((item) => item.cartItemId);
    try {
        const results = await Promise.allSettled(
            ids.map((cartItemId) => s.removeCartItem(cartItemId, { refresh: false })),
        );
        await s.loadCart();
        const failed = results.find((result) => result.status === 'rejected');
        if (failed) cartOperationError.value = cartErrorMessage(failed.reason);
    } catch (error) {
        cartOperationError.value = cartErrorMessage(error);
    } finally {
        cartActionBusy.value = false;
    }
}

async function clearApiCart() {
    if (cartActionBusy.value || cartItems.value.length === 0) return;
    if (!window.confirm('장바구니를 모두 비우시겠습니까?')) return;
    cartActionBusy.value = true;
    cartOperationError.value = '';
    try {
        await s.clearCartItems();
        selectedCartItemIds.value = [];
    } catch (error) {
        cartOperationError.value = cartErrorMessage(error);
        try {
            await s.loadCart();
        } catch {
            // Keep the delete error visible and offer a separate retry action.
        }
    } finally {
        cartActionBusy.value = false;
    }
}

function beginApiCartCheckout() {
    if (
        cartActionBusy.value ||
        pendingCartItemIds.value.length > 0 ||
        s.cartLoading ||
        selectedApiCartItems.value.length === 0
    ) {
        return;
    }

    const { draft, resumed } = beginCheckout(s.member?.memberId, {
        orderType: 'CART',
        cartItemIds: selectedApiCartItems.value.map((item) => Number(item.cartItemId)),
    });
    if (!draft) {
        cartOperationError.value = '선택한 상품을 주문서로 전달하지 못했습니다.';
        return;
    }

    cartOperationError.value = resumed
        ? '이전 주문 요청의 결과가 확인되지 않았습니다. 기존 주문서를 이어서 확인합니다.'
        : '';
    void router.push('/checkout');
}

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
    <section v-if="page === '/cart' && !isMock" class="commerce-cart-page">
        <PageHead eyebrow="YOUR BAG" title="Shopping bag." subtitle="선택한 상품을 확인하세요." />
        <p class="notice commerce-shipping-note">
            배송비는 주문 단계에서 확정됩니다. 현재 장바구니에서는 상품 금액만 표시합니다.
        </p>
        <div
            v-if="s.cartLoading && !s.cartLoaded"
            class="loading"
            role="status"
            aria-busy="true"
            aria-label="장바구니를 불러오는 중"
        >
            <span class="spinner"></span>
            <p>장바구니를 불러오는 중입니다.</p>
        </div>
        <div v-else-if="!s.cartLoaded" class="empty-state" role="alert">
            <p>{{ s.cartError || '장바구니를 불러오지 못했습니다.' }}</p>
            <button class="btn" type="button" :disabled="s.cartLoading" @click="retryCart">
                {{ s.cartLoading ? '불러오는 중...' : '다시 시도' }}
            </button>
        </div>
        <div v-else-if="cartItems.length === 0" class="empty-state">
            <h2>장바구니가 비어 있어요.</h2>
            <p>마음에 드는 상품과 옵션을 골라 담아 보세요.</p>
            <RouterLink class="btn btn-primary" to="/products">쇼핑 계속하기</RouterLink>
        </div>
        <div v-else class="c-commerce-grid">
            <section>
                <div class="c-list-toolbar">
                    <label class="check-row">
                        <input
                            type="checkbox"
                            :checked="allSelectableSelected"
                            :disabled="selectableCartItems.length === 0 || cartActionBusy"
                            @change="toggleAllPurchasable"
                        />전체 선택
                    </label>
                    <div class="cart-toolbar-actions">
                        <span>{{ selectedApiCartItems.length }}개 선택</span>
                        <button
                            class="text-button"
                            type="button"
                            :disabled="selectedApiCartItems.length === 0 || cartActionBusy"
                            @click="removeSelectedApiItems"
                        >
                            선택 삭제
                        </button>
                        <button
                            class="text-button"
                            type="button"
                            :disabled="cartActionBusy || s.cartLoading"
                            @click="clearApiCart"
                        >
                            전체 비우기
                        </button>
                    </div>
                </div>
                <div
                    v-if="cartOperationError || s.cartError"
                    class="notice error cart-error"
                    role="alert"
                >
                    <p>{{ cartOperationError || s.cartError }}</p>
                    <button
                        class="text-button"
                        type="button"
                        :disabled="s.cartLoading"
                        @click="retryCart"
                    >
                        다시 불러오기
                    </button>
                </div>
                <article
                    v-for="item in cartItems"
                    :key="item.cartItemId"
                    class="c-cart-row"
                    :class="{ 'c-unavailable': !item.purchasable }"
                >
                    <input
                        type="checkbox"
                        :checked="selectedCartItemIds.includes(String(item.cartItemId))"
                        :disabled="
                            !item.purchasable || cartActionBusy || isPending(item.cartItemId)
                        "
                        :aria-label="`${item.productName} ${item.size} 옵션 선택`"
                        @change="toggleCartItem(item)"
                    />
                    <RouterLink class="c-cart-image" :to="`/products/${item.productId}`">
                        <img
                            v-if="
                                item.imageUrl && !failedImageIds.includes(String(item.cartItemId))
                            "
                            :src="item.imageUrl"
                            :alt="item.productName"
                            @error="imageFailed(item.cartItemId)"
                        />
                        <span
                            v-else
                            class="c-image-placeholder c-cart-image-placeholder"
                            role="img"
                            aria-label="상품 이미지 없음"
                        >
                            이미지 없음
                        </span>
                    </RouterLink>
                    <div class="c-cart-info">
                        <RouterLink class="c-product-name" :to="`/products/${item.productId}`">
                            {{ item.productName }}
                        </RouterLink>
                        <p class="cart-option-description">
                            <span>사이즈 {{ item.size }}</span>
                            <span v-if="item.color && item.color !== 'DEFAULT'">
                                · {{ item.color }}</span
                            >
                        </p>
                        <p>{{ money(item.price) }}</p>
                        <div class="c-qty-wrap">
                            <div
                                class="quantity"
                                role="group"
                                :aria-label="`${item.productName} 수량`"
                            >
                                <button
                                    class="icon-btn"
                                    type="button"
                                    aria-label="수량 감소"
                                    :disabled="
                                        cartActionBusy ||
                                        s.cartLoading ||
                                        isPending(item.cartItemId) ||
                                        item.quantity <= 1 ||
                                        (!item.purchasable &&
                                            item.unavailableReason !== 'INSUFFICIENT_STOCK')
                                    "
                                    @click="decrement(item)"
                                >
                                    −
                                </button>
                                <span aria-live="polite">{{ item.quantity }}</span>
                                <button
                                    class="icon-btn"
                                    type="button"
                                    aria-label="수량 증가"
                                    :disabled="
                                        cartActionBusy ||
                                        s.cartLoading ||
                                        isPending(item.cartItemId) ||
                                        !item.purchasable ||
                                        item.quantity >= item.stockQuantity
                                    "
                                    @click="increment(item)"
                                >
                                    ＋
                                </button>
                            </div>
                            <button
                                v-if="
                                    item.unavailableReason === 'INSUFFICIENT_STOCK' &&
                                    item.stockQuantity > 0
                                "
                                class="text-button cart-adjust-stock"
                                type="button"
                                :disabled="
                                    cartActionBusy || s.cartLoading || isPending(item.cartItemId)
                                "
                                @click="updateQuantity(item, item.stockQuantity)"
                            >
                                재고 {{ item.stockQuantity }}개로 변경
                            </button>
                        </div>
                        <p v-if="!item.purchasable" class="c-stock-message" role="status">
                            {{ cartUnavailableMessage(item) }}
                        </p>
                    </div>
                    <div class="c-cart-price">
                        <strong>{{ money(item.totalPrice) }}</strong>
                        <button
                            class="icon-btn"
                            type="button"
                            :aria-label="`${item.productName} 장바구니에서 삭제`"
                            :disabled="cartActionBusy || isPending(item.cartItemId)"
                            @click="removeApiCartItem(item.cartItemId)"
                        >
                            ×
                        </button>
                    </div>
                </article>
            </section>
            <aside class="summary-panel c-sticky-summary">
                <h2>Order summary</h2>
                <div class="total-row">
                    <span>구매 가능한 전체 상품 금액</span>
                    <strong>{{ money(s.cart.totalPrice) }}</strong>
                </div>
                <div class="total-row">
                    <span>선택 수량</span>
                    <strong>{{ selectedApiQuantity }}개</strong>
                </div>
                <div class="total-row">
                    <span>선택 상품 금액</span>
                    <strong>{{ money(selectedApiTotal) }}</strong>
                </div>
                <p class="cart-summary-note">배송비는 주문 단계에서 확정됩니다.</p>
                <button
                    class="btn btn-primary btn-wide"
                    type="button"
                    :disabled="
                        selectedApiCartItems.length === 0 ||
                        cartActionBusy ||
                        pendingCartItemIds.length > 0 ||
                        s.cartLoading
                    "
                    @click="beginApiCartCheckout"
                >
                    {{ selectedApiCartItems.length ? '주문서 작성' : '상품을 선택하세요' }}
                </button>
            </aside>
        </div>
    </section>
    <template v-else>
        <p v-if="isMock" class="notice">
            후속 MVP 화면 검증용 · 실제 결제/배송/재고 차감 없음 · 새로고침 시 초기화됩니다.
        </p>
        <template v-if="page === '/cart'"
            ><PageHead
                eyebrow="YOUR BAG"
                title="Shopping bag."
                subtitle="선택한 상품을 확인하세요."
            />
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
                    <RouterLink
                        v-if="selected.length"
                        class="btn btn-primary btn-wide"
                        to="/checkout"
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
                        ><input type="checkbox" v-model="accepted" />테스트 주문에
                        동의합니다.</label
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
</template>
