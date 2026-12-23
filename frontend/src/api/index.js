import { mock } from './mock.js';
import { request } from './client.js';
import * as virtualFitting from './virtual-fitting.js';
import * as stylingReport from './styling-report.js';
import * as fittingArchive from './fitting-archive.js';
import * as cart from './cart.js';
import * as address from './address.js';
import * as order from './order.js';
import * as payment from './payment.js';
import { buildProductsPagePath } from '../catalog-pagination.js';

export const isMock = import.meta.env?.VITE_USE_MOCK === 'true';

const json = (method, body) => ({
    method,
    body,
});

const real = {
    ...virtualFitting,
    ...stylingReport,
    ...fittingArchive,
    ...cart,
    ...address,
    ...order,
    ...payment,
    // 인증
    signup: (data) =>
        request('/auth/signup', {
            ...json('POST', data),
            auth: false,
        }),

    login: (data) =>
        request('/auth/login', {
            ...json('POST', data),
            auth: false,
        }),

    logout: () => request('/auth/logout', json('POST')),

    checkEmail: (email) =>
        request('/auth/email-availability?' + new URLSearchParams({ email }), { auth: false }),

    // 회원정보
    me: () => request('/members/me'),

    updateMe: (data) => request('/members/me', json('PATCH', data)),

    changePassword: (data) => request('/members/me/password', json('PATCH', data)),

    withdraw: (password) => request('/members/me', json('DELETE', { password })),

    // 카테고리 및 상품
    categories: () => request('/categories', { auth: false }),

    styles: () => request('/styles', { auth: false }),

    products: (filters = {}) => {
        const params = new URLSearchParams(
            Object.entries(filters).filter(([, value]) => value !== '' && value != null),
        );

        return request('/products?' + params, { auth: false });
    },

    productsPage: (filters = {}) => request(buildProductsPagePath(filters), { auth: false }),

    product: (id) => request('/products/' + id, { auth: false }),

    // 체형 프로필
    profile: () => request('/members/me/body-profile'),

    submitSurvey: (surveyAnswers) =>
        request(
            '/members/me/body-profile',
            json('PUT', {
                surveyVersion: 2,
                surveyAnswers,
            }),
        ),

    analyze: () => request('/members/me/body-profile/analysis', json('POST')),

    selectFittingType: (selectedFittingType) =>
        request('/members/me/body-profile/fitting-type', json('PUT', { selectedFittingType })),

    // 전신사진
    photo: () => request('/members/me/images/active'),

    photoContent: () =>
        request('/members/me/images/active/content', {
            responseType: 'blob',
        }),

    uploadPhoto: (file) => {
        const form = new FormData();

        form.append('file', file);

        return request('/members/me/images', json('POST', form));
    },

    deletePhoto: () => request('/members/me/images/active', json('DELETE')),

    // 찜
    wishlist: () => request('/wishlists'),

    clearWishlist: () => request('/wishlists', { method: 'DELETE' }),

    setWishlist: (id, on) =>
        request(`/wishlists/${id}`, {
            method: on ? 'PUT' : 'DELETE',
        }),

    // 후속 MVP

    adminProducts: async () => {
        throw new Error('관리자 기능은 준비 중입니다.');
    },

    saveProduct: async () => {
        throw new Error('관리자 기능은 준비 중입니다.');
    },

    stopProduct: async () => {
        throw new Error('관리자 기능은 준비 중입니다.');
    },
};

export const api = isMock ? mock : real;
