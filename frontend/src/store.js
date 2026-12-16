import { defineStore } from 'pinia';

import { api, isMock } from './api/index.js';

import { getAccessToken, setAccessToken, clearAccessToken } from './api/token.js';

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
            if (isMock) {
                [this.wishlist, this.profile, this.photo] = await Promise.all([
                    api.wishlist(),
                    api.profile(),
                    api.photo(),
                ]);

                this.photoUrl = this.photo?.imageUrl || '';

                return;
            }

            this.wishlist = [];

            const results = await Promise.allSettled([
                optionalResource(api.profile()),
                optionalResource(api.photo()),
                optionalResource(api.photoContent()),
                api.wishlist(),
            ]);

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

            if (this.photoUrl.startsWith('blob:')) {
                URL.revokeObjectURL(this.photoUrl);
            }
            this.photoUrl =
                results[2].status === 'fulfilled' && results[2].value
                    ? URL.createObjectURL(results[2].value)
                    : '';

            const failed = results.find((result) => result.status === 'rejected');

            this.error = failed ? failed.reason.message : '';
        },

        async signIn(data, signup = false) {
            if (isMock) {
                this.member = await (signup ? api.signup(data) : api.login(data));
            } else {
                if (signup) {
                    await api.signup(data);
                }

                const result = await api.login({
                    email: data.email,
                    password: data.password,
                });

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
            if (!isMock) {
                clearAccessToken();
            }

            this.member = null;
            this.wishlist = [];
            this.profile = null;
            this.photo = null;
            if (this.photoUrl.startsWith('blob:')) {
                URL.revokeObjectURL(this.photoUrl);
            }
            this.photoUrl = '';
            this.error = '';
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

        async refreshProducts() {
            this.products = await api.products();
        },
    },
});
