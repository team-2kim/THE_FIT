import products from '../mocks/products.js';
import categories from '../mocks/categories.js';
import styles from '../mocks/styles.js';
import { filterProducts, validAnswers, withMockDefaultOption } from './domain.js';
import questions from '../mocks/questions.js';
import { normalizeAddressPhone } from '../address-domain.js';
const key = 'the-fit-mvp1-v1';
const clone = (x) => JSON.parse(JSON.stringify(x));
const now = () => new Date().toISOString();
const initial = () => ({
    products: clone(products),
    members: [
        {
            memberId: 1,
            email: 'fit@example.com',
            nickname: '지우',
            name: null,
            phone: null,
            role: 'USER',
            status: 'ACTIVE',
        },
        {
            memberId: 2,
            email: 'admin@example.com',
            nickname: '관리자',
            name: null,
            phone: null,
            role: 'ADMIN',
            status: 'ACTIVE',
        },
    ],
    profiles: {},
    images: {},
    wishlists: { 1: [1, 5] },
});
let db;
try {
    db = JSON.parse(localStorage.getItem(key)) || initial();
} catch {
    db = initial();
}
let currentId = null;
try {
    currentId = Number(sessionStorage.getItem(key)) || null;
} catch {}
const save = () => localStorage.setItem(key, JSON.stringify(db));
const fail = (message) => {
    throw new Error(message);
};
const member = () => db.members.find((m) => m.memberId === currentId && m.status === 'ACTIVE');
const auth = () => member() || fail('로그인이 필요합니다.');
const admin = () => {
    if (auth().role !== 'ADMIN') fail('관리자 권한이 필요합니다.');
};
const session = (id) => {
    currentId = id;
    if (id) sessionStorage.setItem(key, id);
    else sessionStorage.removeItem(key);
};
const addressRows = new Map();
let nextMockAddressId = 1;
const currentAddressRows = () => {
    const m = auth();
    if (!addressRows.has(m.memberId)) addressRows.set(m.memberId, []);
    return addressRows.get(m.memberId);
};
const addressView = ({ createdOrder, memberId, ...address }) => address;
const orderedAddressRows = (rows) =>
    [...rows].sort(
        (first, second) =>
            Number(Boolean(second.isDefault)) - Number(Boolean(first.isDefault)) ||
            second.createdOrder - first.createdOrder,
    );
// 실제 비밀번호나 개인 사진 원본은 저장하지 않는 데모입니다. 로그인은 테스트용 입력만 확인합니다.
let photoUrls = {};
const activePhoto = () => {
    const m = auth();
    const img = db.images[m.memberId];
    return img?.isActive ? { ...img, imageUrl: photoUrls[m.memberId] || null } : null;
};
export const mock = {
    async me() {
        return clone(member() || null);
    },
    async login({ email, password }) {
        const m = db.members.find(
            (x) => x.email === email.trim().toLowerCase() && x.status === 'ACTIVE',
        );
        if (!m || !password) fail('등록된 데모 계정과 비밀번호를 입력하세요.');
        session(m.memberId);
        return clone(m);
    },
    async logout() {
        session(null);
    },
    async signup({ email, nickname, name, phone, password }) {
        email = email.trim().toLowerCase();
        if (db.members.some((m) => m.email === email)) fail('이미 등록된 이메일입니다.');
        if (!nickname.trim() || password.length < 8)
            fail('닉네임과 8자 이상 비밀번호를 입력하세요.');
        const m = {
            memberId: Date.now(),
            email,
            nickname,
            name: name || null,
            phone: phone || null,
            role: 'USER',
            status: 'ACTIVE',
            createdAt: now(),
        };
        db.members.push(m);
        save();
        session(m.memberId);
        return clone(m);
    },
    async updateMe(data) {
        const m = auth();
        for (const k of ['nickname', 'name', 'phone']) if (k in data) m[k] = data[k];
        m.updatedAt = now();
        save();
        return clone(m);
    },
    async getAddresses() {
        return clone(orderedAddressRows(currentAddressRows()).map(addressView));
    },
    async getAddress(addressId) {
        const address = currentAddressRows().find((item) => item.addressId === Number(addressId));
        if (!address) fail('배송지를 찾을 수 없습니다.');
        return clone(addressView(address));
    },
    async createAddress(data) {
        const m = auth();
        const rows = currentAddressRows();
        const isDefault = rows.length === 0 || data.isDefault === true;
        if (isDefault) rows.forEach((item) => (item.isDefault = false));
        const address = {
            addressId: nextMockAddressId++,
            addressName: data.addressName.trim(),
            recipientName: data.recipientName.trim(),
            recipientPhone: normalizeAddressPhone(data.recipientPhone),
            postalCode: data.postalCode.trim(),
            address: data.address.trim(),
            addressDetail: data.addressDetail?.trim() || null,
            isDefault,
            memberId: m.memberId,
            createdOrder: Date.now() + nextMockAddressId,
        };
        rows.push(address);
        return clone(addressView(address));
    },
    async updateAddress(addressId, data) {
        const address = currentAddressRows().find((item) => item.addressId === Number(addressId));
        if (!address) fail('배송지를 찾을 수 없습니다.');
        if (data.isDefault === false && address.isDefault) {
            fail('기본 배송지는 다른 배송지를 기본 배송지로 지정한 뒤 해제할 수 있습니다.');
        }
        for (const field of ['addressName', 'recipientName', 'postalCode', 'address']) {
            if (Object.hasOwn(data, field)) address[field] = data[field].trim();
        }
        if (Object.hasOwn(data, 'recipientPhone')) {
            address.recipientPhone = normalizeAddressPhone(data.recipientPhone);
        }
        if (Object.hasOwn(data, 'addressDetail')) {
            address.addressDetail = data.addressDetail?.trim() || null;
        }
        if (data.isDefault === true) {
            currentAddressRows().forEach(
                (item) => (item.isDefault = item.addressId === address.addressId),
            );
        }
        return clone(addressView(address));
    },
    async deleteAddress(addressId) {
        const rows = currentAddressRows();
        const index = rows.findIndex((item) => item.addressId === Number(addressId));
        if (index < 0) fail('배송지를 찾을 수 없습니다.');
        const [removed] = rows.splice(index, 1);
        if (removed.isDefault && rows.length) {
            const latest = [...rows].sort(
                (first, second) => second.createdOrder - first.createdOrder,
            )[0];
            rows.forEach((item) => (item.isDefault = item.addressId === latest.addressId));
        }
    },
    async setDefaultAddress(addressId) {
        const rows = currentAddressRows();
        const address = rows.find((item) => item.addressId === Number(addressId));
        if (!address) fail('배송지를 찾을 수 없습니다.');
        rows.forEach((item) => (item.isDefault = item.addressId === address.addressId));
        return clone(addressView(address));
    },
    async withdraw() {
        const m = auth();
        m.status = 'WITHDRAWN';
        m.deletedAt = now();
        delete db.profiles[m.memberId];
        delete db.wishlists[m.memberId];
        delete db.images[m.memberId];
        addressRows.delete(m.memberId);
        if (photoUrls[m.memberId]) URL.revokeObjectURL(photoUrls[m.memberId]);
        delete photoUrls[m.memberId];
        save();
        session(null);
    },
    async categories() {
        return clone(categories);
    },
    async styles() {
        return clone(styles);
    },
    async products(filters) {
        return clone(filterProducts(db.products, filters));
    },
    async productsPage(filters = {}) {
        const page = Number(filters.page ?? 1);
        const size = Number(filters.size ?? 100);
        const sort = filters.sort || 'new';
        if (!Number.isInteger(page) || page < 1 || page > 100000) {
            fail('페이지 번호는 1 이상이어야 합니다.');
        }
        if (!Number.isInteger(size) || size < 1 || size > 100) {
            fail('페이지 크기는 1~100이어야 합니다.');
        }
        if (!['new', 'low', 'high'].includes(sort)) {
            fail('정렬 조건이 올바르지 않습니다.');
        }

        const selectedCategoryId = Number(filters.categoryId);
        const selectedCategory = categories.find(
            (category) => category.categoryId === selectedCategoryId,
        );
        const categoryIds = !filters.categoryId
            ? null
            : selectedCategory && !selectedCategory.parentCategoryId
              ? [
                    selectedCategory.categoryId,
                    ...categories
                        .filter((category) => category.parentCategoryId === selectedCategoryId)
                        .map((category) => category.categoryId),
                ]
              : [selectedCategoryId];
        const filtered = filterProducts(db.products, {
            ...filters,
            categoryId: undefined,
            sort,
        }).filter((product) => !categoryIds || categoryIds.includes(Number(product.categoryId)));
        const totalElements = filtered.length;
        const totalPages = Math.ceil(totalElements / size);
        const offset = (page - 1) * size;

        return clone({
            items: filtered.slice(offset, offset + size),
            page,
            size,
            totalElements,
            totalPages,
            hasNext: page < totalPages,
        });
    },
    async product(id) {
        const p = db.products.find((p) => p.productId === Number(id) && p.status === 'ON_SALE');
        return clone(withMockDefaultOption(p || null));
    },
    async wishlist() {
        const m = auth();
        return clone(
            db.products.filter((p) => (db.wishlists[m.memberId] || []).includes(p.productId)),
        );
    },
    async setWishlist(id, on) {
        const m = auth();
        id = Number(id);
        if (on && !db.products.some((p) => p.productId === id && p.status === 'ON_SALE'))
            fail('판매 중인 상품만 찜할 수 있습니다.');
        const ids = new Set(db.wishlists[m.memberId] || []);
        on ? ids.add(id) : ids.delete(id);
        db.wishlists[m.memberId] = [...ids];
        save();
        return this.wishlist();
    },
    async clearWishlist() {
        const m = auth();
        db.wishlists[m.memberId] = [];
        save();
    },
    async profile() {
        return clone(db.profiles[auth().memberId] || null);
    },
    async submitSurvey(answers) {
        const m = auth();
        if (
            !validAnswers(
                answers,
                questions.map((q) => q.id),
            )
        )
            fail('모든 문항에 응답하세요.');
        const previous = db.profiles[m.memberId];
        const p = {
            memberId: m.memberId,
            surveyVersion: 2,
            surveyAnswers: clone(answers),
            bodyType: null,
            bodyTags: null,
            typeScores: null,
            analysisText: null,
            classificationVersion: null,
            analysisStatus: 'PENDING',
            analyzedAt: null,
            createdAt: previous?.createdAt || now(),
            updatedAt: now(),
        };
        db.profiles[m.memberId] = p;
        save();
        return clone(p);
    },
    async analyze() {
        return this.simulateAnalysis('COMPLETED');
    },
    async selectFittingType(selectedFittingType) {
        const p = db.profiles[auth().memberId];
        if (!p?.candidateBodyTypes?.includes(selectedFittingType))
            fail('선택 가능한 유형이 아닙니다.');
        p.bodyType = selectedFittingType;
        p.selectedFittingType = selectedFittingType;
        p.fittingBodyType = selectedFittingType;
        p.updatedAt = now();
        save();
        return clone(p);
    },
    async simulateAnalysis(status) {
        const m = auth();
        const p = db.profiles[m.memberId];
        if (!p) fail('설문을 먼저 제출하세요.');
        if (!['PROCESSING', 'COMPLETED', 'INCONCLUSIVE', 'FAILED'].includes(status))
            fail('잘못된 상태');
        p.analysisStatus = status;
        p.bodyType = status === 'COMPLETED' ? 'STRAIGHT' : null;
        p.fittingBodyType = p.bodyType;
        p.selectedFittingType = null;
        p.candidateBodyTypes = status === 'INCONCLUSIVE' ? ['STRAIGHT', 'WAVE'] : [];
        p.bodyTags = status === 'COMPLETED' ? ['데모 태그'] : null;
        p.typeScores = status === 'COMPLETED' ? { STRAIGHT: 3, WAVE: 1, NATURAL: 1 } : null;
        p.analysisText =
            status === 'COMPLETED'
                ? '화면 확인용 샘플 결과이며 실제 체형 판정이 아닙니다.'
                : status === 'INCONCLUSIVE'
                  ? '판정 보류 예시입니다.'
                  : null;
        p.classificationVersion = 'MOCK_ONLY';
        p.analyzedAt = ['COMPLETED', 'INCONCLUSIVE'].includes(status) ? now() : null;
        p.updatedAt = now();
        save();
        return clone(p);
    },
    async photo() {
        return activePhoto();
    },
    async uploadPhoto(file) {
        const m = auth();
        if (
            !['image/jpeg', 'image/png', 'image/webp'].includes(file.type) ||
            file.size > 10 * 1024 * 1024
        )
            fail('JPG, PNG, WEBP 파일(10MB 이하)을 선택하세요.');
        if (photoUrls[m.memberId]) URL.revokeObjectURL(photoUrls[m.memberId]);
        photoUrls[m.memberId] = URL.createObjectURL(file);
        db.images[m.memberId] = {
            imageId: Date.now(),
            memberId: m.memberId,
            imageKey: 'mock/' + Date.now(),
            originalFilename: file.name,
            contentType: file.type,
            fileSize: file.size,
            isActive: true,
            createdAt: now(),
            deletedAt: null,
        };
        save();
        return activePhoto();
    },
    async deletePhoto() {
        const m = auth();
        if (photoUrls[m.memberId]) URL.revokeObjectURL(photoUrls[m.memberId]);
        delete photoUrls[m.memberId];
        if (db.images[m.memberId]) {
            db.images[m.memberId].isActive = false;
            db.images[m.memberId].deletedAt = now();
            save();
        }
    },
    async adminProducts() {
        admin();
        return clone(db.products);
    },
    async saveProduct(data) {
        admin();
        if (
            !data.productName.trim() ||
            !data.imageUrl.trim() ||
            !Number.isInteger(data.price) ||
            data.price < 0 ||
            !Number.isInteger(data.stockQuantity) ||
            data.stockQuantity < 0 ||
            !categories.some((c) => c.categoryId === data.categoryId) ||
            !styles.some((s) => s.styleId === data.styleId) ||
            !['ON_SALE', 'OFF_SALE'].includes(data.status)
        )
            fail('필수 상품 정보를 확인하세요.');
        const old = db.products.find((p) => p.productId === data.productId);
        const p = {
            ...data,
            productId: old?.productId || Date.now(),
            createdAt: old?.createdAt || now(),
            updatedAt: now(),
        };
        if (old) Object.assign(old, p);
        else db.products.push(p);
        save();
        return clone(p);
    },
    async stopProduct(id) {
        admin();
        const p = db.products.find((x) => x.productId === id);
        if (!p) fail('상품이 없습니다.');
        p.status = 'OFF_SALE';
        p.updatedAt = now();
        save();
    },
};
