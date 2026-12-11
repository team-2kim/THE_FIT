import { createRouter, createWebHistory } from 'vue-router';

const views = import.meta.glob('./views/*.vue');
const view = (name) => views[`./views/${name}.vue`];
const authenticatedPreview = { auth: true, preview: true };
const adminPreview = { admin: true, preview: true };

export const router = createRouter({
    history: createWebHistory(),
    scrollBehavior: () => ({ top: 0 }),
    routes: [
        { path: '/', component: view('Home') },
        { path: '/products', component: view('Catalog') },
        { path: '/products/:id', component: view('Detail') },
        { path: '/login', component: view('Auth') },
        { path: '/signup', component: view('Auth') },
        { path: '/survey', component: view('Survey'), meta: { auth: true } },
        { path: '/profile', component: view('Profile'), meta: { auth: true } },
        { path: '/photo', component: view('Photo'), meta: { auth: true } },
        { path: '/wishlist', component: view('Wishlist'), meta: authenticatedPreview },
        { path: '/fitting', component: view('Fitting'), meta: authenticatedPreview },
        { path: '/mypage', component: view('Account'), meta: { auth: true } },
        { path: '/mypage/edit', component: view('Account'), meta: { auth: true } },
        { path: '/mypage/withdraw', component: view('Account'), meta: { auth: true } },
        { path: '/admin', component: view('Admin'), meta: adminPreview },
        { path: '/admin/products/new', component: view('ProductEditor'), meta: adminPreview },
        { path: '/admin/products/:id', component: view('ProductEditor'), meta: adminPreview },
        {
            path: '/fitting-processing',
            component: view('FittingProcessing'),
            meta: authenticatedPreview,
        },
        {
            path: '/fitting/results/:id',
            component: view('FittingResult'),
            meta: authenticatedPreview,
        },
        {
            path: '/fitting/results/:id/report',
            component: view('FittingResult'),
            meta: authenticatedPreview,
        },
        { path: '/fitting/closet', component: view('Closet'), meta: authenticatedPreview },
        { path: '/cart', component: view('Commerce'), meta: authenticatedPreview },
        { path: '/checkout', component: view('Commerce'), meta: authenticatedPreview },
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
