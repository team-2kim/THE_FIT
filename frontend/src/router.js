import { createRouter, createWebHistory } from 'vue-router';
import { resolveCatalogActivation } from './catalog-navigation.js';
import { isMock } from './api/index.js';

const views = import.meta.glob('./views/*.vue');
const view = (name) => views[`./views/${name}.vue`];
const authenticatedPreview = { auth: true, preview: true };
const adminPreview = { admin: true, preview: true };

export const router = createRouter({
    history: createWebHistory(),
    scrollBehavior: async (to, from, savedPosition) => {
        const catalogPosition = to.path === '/products' ? savedPosition : null;
        await resolveCatalogActivation(catalogPosition);
        return catalogPosition || { top: 0 };
    },
    routes: [
        { path: '/', component: view('Home') },
        { path: '/products', component: view('Catalog') },
        { path: '/products/:id', component: view('Detail') },
        { path: '/login', component: view('Auth') },
        { path: '/signup', component: view('Auth') },
        { path: '/survey', component: view('Survey'), meta: { auth: true } },
        { path: '/profile', component: view('Profile'), meta: { auth: true } },
        { path: '/photo', component: view('Photo'), meta: { auth: true } },
        { path: '/wishlist', component: view('Wishlist'), meta: { auth: true } },
        { path: '/fitting', component: view('Fitting'), meta: { auth: true } },
        { path: '/mypage', component: view('Account'), meta: { auth: true } },
        { path: '/mypage/edit', component: view('Account'), meta: { auth: true } },
        { path: '/mypage/addresses', component: view('Addresses'), meta: { auth: true } },
        { path: '/mypage/closet', component: view('MypageCloset'), meta: { auth: true } },
        {
            path: '/mypage/orders',
            component: isMock ? view('Commerce') : view('Orders'),
            meta: { auth: true },
        },
        {
            path: '/mypage/orders/:orderNumber',
            component: isMock ? view('Commerce') : view('Orders'),
            meta: { auth: true },
        },
        { path: '/mypage/withdraw', component: view('Account'), meta: { auth: true } },
        { path: '/admin', component: view('Admin'), meta: adminPreview },
        { path: '/admin/products/new', component: view('ProductEditor'), meta: adminPreview },
        { path: '/admin/products/:id', component: view('ProductEditor'), meta: adminPreview },
        {
            path: '/fitting-processing',
            component: view('FittingProcessing'),
            meta: { auth: true },
        },
        {
            path: '/fitting/results/:id',
            component: view('FittingResult'),
            meta: { auth: true },
        },
        {
            path: '/fitting/results/:id/report',
            component: view('FittingResult'),
            meta: { auth: true },
        },
        { path: '/fitting/closet', component: view('Closet'), meta: { auth: true } },
        { path: '/cart', component: view('Commerce'), meta: { auth: true } },
        {
            path: '/checkout',
            component: isMock ? view('Commerce') : view('Checkout'),
            meta: isMock ? authenticatedPreview : { auth: true },
        },
        {
            path: '/payment/pending/:orderNumber',
            component: view('PaymentPending'),
            meta: { auth: true },
        },
        { path: '/pay/mobile', component: view('PaymentMobile'), meta: { paymentFlow: true } },
        { path: '/pay/success', component: view('PaymentSuccess'), meta: { paymentFlow: true } },
        { path: '/pay/fail', component: view('PaymentFail'), meta: { paymentFlow: true } },
        { path: '/payment-processing', component: view('Commerce'), meta: authenticatedPreview },
        { path: '/payment-success', component: view('Commerce'), meta: authenticatedPreview },
        { path: '/payment-failure', component: view('Commerce'), meta: authenticatedPreview },
        { path: '/orders', component: view('Commerce'), meta: authenticatedPreview },
        { path: '/orders/:id', component: view('Commerce'), meta: authenticatedPreview },
        { path: '/forgot-password', component: view('Recovery'), meta: { preview: true } },
        { path: '/reset-password', component: view('Recovery'), meta: { preview: true } },
        { path: '/withdraw-done', component: view('WithdrawDone') },
        { path: '/403', component: view('Forbidden') },
        { path: '/admin/orders', component: view('AdminOrders'), meta: adminPreview },
        { path: '/admin/orders/:id', component: view('AdminOrders'), meta: adminPreview },
        { path: '/body-result', redirect: '/profile' },
        { path: '/closet', redirect: '/fitting/closet' },
        { path: '/compare', redirect: '/fitting/closet' },
        { path: '/withdraw', redirect: '/mypage/withdraw' },
        { path: '/admin/products', redirect: '/admin' },
        { path: '/admin/product-new', redirect: '/admin/products/new' },
        { path: '/:pathMatch(.*)*', component: view('NotFound') },
    ],
});
