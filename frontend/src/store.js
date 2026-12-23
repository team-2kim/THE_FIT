import { defineStore } from 'pinia';

import { api, isMock } from './api/index.js';

import { getAccessToken, setAccessToken, clearAccessToken } from './api/token.js';
import { clearCheckoutDraft } from './api/order-domain.js';

const emptyCart = () => ({ items: [], itemCount: 0, totalQuantity: 0, totalPrice: 0 });

async function optionalResource(promise) {
    try {
        return await promise;
    } catch (error) {
        if (error.status === 404) {
            return null;
        }
        throw error;
    }
}

export const useShop = defineStore('shop', {
    state: () => ({
        member: null,
        products: [],
        categories: [],
        styles: [],
        wishlist: [],
        cart: emptyCart(),
        cartOwnerId: null,
        cartLoading: false,
        cartLoaded: false,
        cartError: '',
        cartLoadVersion: 0,
        profile: null,
        photo: null,
        photoUrl: '',
        message: '',
        error: '',
    }),

    actions: {
        async init() {
            [this.categories, this.styles, this.products] = await Promise.all([
                api.categories(),
                api.styles(),
                api.products(),
            ]);

            if (!isMock && !getAccessToken()) {
                this.clear();
                return;
            }

            try {
                this.member = await api.me();
            } catch (error) {
                if (isMock || error.status === 401) {
                    this.clear();
                    return;
                }

                throw error;
            }

            if (this.member) {
                await this.loadPersonal();
            }
        },

        async loadPersonal() {
            const memberId = this.member?.memberId;

            if (isMock) {
                const [wishlist, profile, photo] = await Promise.all([
                    api.wishlist(),
                    api.profile(),
                    api.photo(),
                ]);

                if (this.member?.memberId !== memberId) return;

                this.wishlist = wishlist;
                this.profile = profile;
                this.photo = photo;
                this.photoUrl = this.photo?.imageUrl || '';

                return;
            }

            this.wishlist = [];

            const results = await Promise.allSettled([
                optionalResource(api.profile()),
                optionalResource(api.photo()),
                optionalResource(api.photoContent()),
                api.wishlist(),
                this.loadCart(),
            ]);

            if (this.member?.memberId !== memberId) return;

            if (
                results.some(
                    (result) => result.status === 'rejected' && result.reason?.status === 401,
                )
            ) {
                this.clear();
                return;
            }

            this.profile = results[0].status === 'fulfilled' ? results[0].value : null;
            this.photo = results[1].status === 'fulfilled' ? results[1].value : null;

            this.wishlist = results[3].status === 'fulfilled' ? results[3].value : [];

            const cartResult = results[4];
            if (cartResult.status === 'rejected' && cartResult.reason?.status !== 401) {
                this.cartError = cartResult.reason?.message || '장바구니를 불러오지 못했습니다.';
            }

            if (this.photoUrl.startsWith('blob:')) {
                URL.revokeObjectURL(this.photoUrl);
            }
            this.photoUrl =
                results[2].status === 'fulfilled' && results[2].value
                    ? URL.createObjectURL(results[2].value)
                    : '';

            const failed = results.slice(0, 4).find((result) => result.status === 'rejected');

            this.error = failed ? failed.reason.message : '';
        },

        async signIn(data, signup = false) {
            if (isMock) {
                const member = await (signup ? api.signup(data) : api.login(data));
                if (this.member?.memberId !== member.memberId) {
                    this.resetCart();
                    clearCheckoutDraft();
                }
                this.member = member;
            } else {
                if (signup) {
                    await api.signup(data);
                }

                const result = await api.login({
                    email: data.email,
                    password: data.password,
                });

                if (this.member?.memberId !== result.member?.memberId) {
                    this.resetCart();
                    clearCheckoutDraft();
                }
                setAccessToken(result.accessToken);

                this.member = result.member;
            }

            await this.loadPersonal();

            if (!this.member) {
                throw new Error('다시 로그인해 주세요.');
            }
        },

        async logout() {
            try {
                await api.logout();
            } catch (error) {
                if (error.status !== 401) {
                    throw error;
                }
            }

            this.clear();
        },

        clear() {
            clearCheckoutDraft();
            if (!isMock) {
                clearAccessToken();
            }

            this.member = null;
            this.resetCart();
            this.wishlist = [];
            this.profile = null;
            this.photo = null;
            if (this.photoUrl.startsWith('blob:')) {
                URL.revokeObjectURL(this.photoUrl);
            }
            this.photoUrl = '';
            this.error = '';
        },

        resetCart() {
            this.cartLoadVersion += 1;
            this.cart = emptyCart();
            this.cartOwnerId = null;
            this.cartLoading = false;
            this.cartLoaded = false;
            this.cartError = '';
        },

        async loadCart() {
            if (isMock) return this.cart;
            if (!this.member) {
                this.resetCart();
                return this.cart;
            }

            const memberId = this.member.memberId;
            const version = this.cartLoadVersion + 1;
            this.cartLoadVersion = version;
            this.cartOwnerId = memberId;
            this.cartLoading = true;
            this.cartError = '';

            try {
                const response = await api.getCartItems();
                if (version !== this.cartLoadVersion || this.member?.memberId !== memberId) {
                    return this.cart;
                }

                const items = Array.isArray(response?.items) ? response.items : [];
                this.cart = {
                    items,
                    itemCount: Number.isFinite(Number(response?.itemCount))
                        ? Number(response.itemCount)
                        : items.length,
                    totalQuantity: Number.isFinite(Number(response?.totalQuantity))
                        ? Number(response.totalQuantity)
                        : items.reduce((sum, item) => sum + Number(item.quantity || 0), 0),
                    totalPrice: Number.isFinite(Number(response?.totalPrice))
                        ? Number(response.totalPrice)
                        : 0,
                };
                this.cartLoaded = true;
                return this.cart;
            } catch (error) {
                if (version !== this.cartLoadVersion || this.member?.memberId !== memberId) {
                    return this.cart;
                }

                this.cartError = error.message || '장바구니를 불러오지 못했습니다.';
                if (error.status === 401) this.clear();
                throw error;
            } finally {
                if (version === this.cartLoadVersion) this.cartLoading = false;
            }
        },

        async refreshCartAfterMutation() {
            try {
                await this.loadCart();
                return true;
            } catch {
                return false;
            }
        },

        async addCartItem(productOptionId, quantity = 1) {
            if (!this.member) throw new Error('로그인이 필요합니다.');
            try {
                const item = await api.addCartItem(productOptionId, quantity);
                const cartSynced = await this.refreshCartAfterMutation();
                return { item, cartSynced };
            } catch (error) {
                if (error.status === 401) this.clear();
                throw error;
            }
        },

        async addCartItemsBatch(items) {
            if (!this.member) throw new Error('로그인이 필요합니다.');
            try {
                const response = await api.addCartItemsBatch(items);
                const cartSynced = await this.refreshCartAfterMutation();
                return { response, cartSynced };
            } catch (error) {
                if (error.status === 401) this.clear();
                throw error;
            }
        },

        async updateCartItem(cartItemId, quantity) {
            if (!this.member) throw new Error('로그인이 필요합니다.');
            try {
                const item = await api.updateCartItem(cartItemId, quantity);
                const cartSynced = await this.refreshCartAfterMutation();
                return { item, cartSynced };
            } catch (error) {
                if (error.status === 401) this.clear();
                throw error;
            }
        },

        async removeCartItem(cartItemId, { refresh = true } = {}) {
            if (!this.member) throw new Error('로그인이 필요합니다.');
            try {
                const result = await api.deleteCartItem(cartItemId);
                const cartSynced = refresh ? await this.refreshCartAfterMutation() : null;
                return { result, cartSynced };
            } catch (error) {
                if (error.status === 401) this.clear();
                throw error;
            }
        },

        async clearCartItems() {
            if (!this.member) throw new Error('로그인이 필요합니다.');
            try {
                const result = await api.clearCart();
                this.resetCart();
                this.cartOwnerId = this.member?.memberId ?? null;
                this.cartLoaded = true;
                return result;
            } catch (error) {
                if (error.status === 401) this.clear();
                throw error;
            }
        },

        async heart(id) {
            if (!this.member) {
                throw new Error('로그인이 필요합니다.');
            }

            const productId = Number(id);

            const liked = this.wishlist.some((product) => product.productId === productId);

            try {
                await api.setWishlist(productId, !liked);

                this.wishlist = await api.wishlist();
            } catch (error) {
                if (error.status === 401) {
                    this.clear();
                }

                throw error;
            }
        },

        async clearWishlist() {
            const memberId = this.member?.memberId;
            if (memberId == null) throw new Error('로그인이 필요합니다.');

            try {
                await api.clearWishlist();
                if (this.member?.memberId === memberId) this.wishlist = [];
                return { recovered: false };
            } catch (error) {
                if (error.status === 401) {
                    this.clear();
                    throw error;
                }

                // DELETE 응답이 유실됐을 수 있으므로 서버 목록을 확인한 뒤에만 성공으로 처리합니다.
                try {
                    const currentWishlist = await api.wishlist();
                    if (this.member?.memberId !== memberId) throw error;
                    this.wishlist = currentWishlist;
                    if (currentWishlist.length === 0) return { recovered: true };
                } catch (refreshError) {
                    if (refreshError.status === 401) this.clear();
                    throw error;
                }
                throw error;
            }
        },

        async refreshProducts() {
            this.products = await api.products();
        },
    },
});
