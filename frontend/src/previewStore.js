import { defineStore } from 'pinia';
import { useShop } from './store.js';
import { makeResult } from './api/preview-domain.js';
// ERD에 아직 없는 후속 MVP 데이터. 브라우저 메모리에서만 관리.
export const usePreview = defineStore('preview', {
    state: () => ({ accounts: {} }),
    getters: {
        data(s) {
            const id = useShop().member?.memberId;
            return s.accounts[id] || { cart: [], results: [], orders: [], pending: null };
        },
    },
    actions: {
        ensure() {
            const id = useShop().member?.memberId;
            if (!id) throw Error('로그인이 필요합니다.');
            return (this.accounts[id] ??= { cart: [], results: [], orders: [], pending: null });
        },
        add(p, qty = 1) {
            const d = this.ensure();
            const line = d.cart.find((x) => x.productId === p.productId);
            if (
                p.status !== 'ON_SALE' ||
                !p.stockQuantity ||
                qty + (line?.qty || 0) > p.stockQuantity
            )
                throw Error('재고를 확인해 주세요.');
            if (line) line.qty += qty;
            else d.cart.push({ ...p, qty, checked: true });
        },
        result(items, url) {
            const r = makeResult(items, url);
            this.ensure().results.unshift(r);
            return r;
        },
        removeResult(id) {
            const d = this.ensure();
            const old = d.results.find((x) => x.id === id);
            if (old?.originalUrl?.startsWith('blob:')) URL.revokeObjectURL(old.originalUrl);
            d.results = d.results.filter((x) => x.id !== id);
        },
        clearMember(id) {
            const a = this.accounts[id];
            for (const result of a?.results || [])
                if (result.originalUrl?.startsWith('blob:'))
                    URL.revokeObjectURL(result.originalUrl);
            if (a?.pending?.originalUrl?.startsWith('blob:'))
                URL.revokeObjectURL(a.pending.originalUrl);
            delete this.accounts[id];
        },
    },
});
