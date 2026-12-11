<script setup>
import { computed, ref } from 'vue';
import { useRoute } from 'vue-router';
import { usePreview } from '../previewStore.js';
import PageHead from '../components/PageHead.vue';
const p = usePreview(),
    route = useRoute(),
    query = ref(''),
    filter = ref(''),
    orders = computed(() => Object.values(p.accounts).flatMap((a) => a.orders)),
    items = computed(() =>
        orders.value.filter(
            (o) =>
                (!filter.value || o.status === filter.value) && String(o.id).includes(query.value),
        ),
    ),
    order = computed(() => orders.value.find((o) => String(o.id) === route.params.id)),
    statuses = ['접수', '배송', '완료', '취소 검토 요청', '취소 완료', '취소 거절'];
const next = ref('');
function update() {
    if (order.value && statuses.includes(next.value)) order.value.status = next.value;
}
</script>
<template>
    <PageHead
        eyebrow="ADMINISTRATION"
        :title="route.params.id ? 'Order detail.' : 'Order management.'"
        ><RouterLink class="btn" to="/admin">상품 관리</RouterLink></PageHead
    >
    <p class="notice">
        후속 MVP · 현재 브라우저 세션의 테스트 주문만 관리합니다. 서버 권한 검증 및 주문 DB는
        미연동입니다.
    </p>
    <template v-if="route.params.id && order"
        ><section class="panel">
            <h2>주문 {{ order.id }}</h2>
            <p>상태: {{ order.status }}</p>
            <p>{{ order.recipient }} · {{ order.phone }}</p>
            <p>{{ order.address }}</p>
            <div v-for="x in order.items" :key="x.productId" class="c-snapshot-line">
                <img :src="x.imageUrl" :alt="x.productName" />
                <div>{{ x.productName }} × {{ x.qty }}</div>
            </div>
            <label class="field"
                >변경할 상태<select v-model="next">
                    <option value="">선택</option>
                    <option v-for="st in statuses" :key="st">{{ st }}</option>
                </select></label
            ><button class="btn btn-primary" :disabled="!next" @click="update">
                상태 변경 (Mock)</button
            ><RouterLink class="btn" to="/admin/orders">목록</RouterLink>
        </section></template
    ><template v-else
        ><div class="c-admin-toolbar">
            <input class="input" v-model="query" placeholder="주문번호 검색" /><select
                class="input"
                v-model="filter"
            >
                <option value="">모든 상태</option>
                <option v-for="st in statuses" :key="st">{{ st }}</option>
            </select>
        </div>
        <div class="table-wrap">
            <table class="data-table">
                <thead>
                    <tr>
                        <th>주문번호</th>
                        <th>받는 분</th>
                        <th>금액</th>
                        <th>상태</th>
                        <th>관리</th>
                    </tr>
                </thead>
                <tbody>
                    <tr v-for="o in items" :key="o.id">
                        <td>{{ o.id }}</td>
                        <td>{{ o.recipient }}</td>
                        <td>{{ o.amount.toLocaleString() }}원</td>
                        <td>{{ o.status }}</td>
                        <td><RouterLink :to="'/admin/orders/' + o.id">상세 →</RouterLink></td>
                    </tr>
                    <tr v-if="!items.length">
                        <td colspan="5">테스트 주문이 없습니다.</td>
                    </tr>
                </tbody>
            </table>
        </div></template
    >
</template>
