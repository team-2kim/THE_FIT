import test from 'node:test';
import assert from 'node:assert/strict';

const persistent = new Map();
const session = new Map();
globalThis.localStorage = {
    getItem: (key) => persistent.get(key) ?? null,
    setItem: (key, value) => persistent.set(key, value),
    removeItem: (key) => persistent.delete(key),
};
globalThis.sessionStorage = {
    getItem: (key) => session.get(key) ?? null,
    setItem: (key, value) => session.set(key, value),
    removeItem: (key) => session.delete(key),
};

test('mock address CRUD is per-member, applies default rules, and does not persist address PII', async () => {
    const { mock } = await import('../src/api/mock.js?address-fixture');
    await mock.login({ email: 'fit@example.com', password: 'test' });

    const first = await mock.createAddress({
        addressName: '집',
        recipientName: '홍길동',
        recipientPhone: '010-1234-5678',
        postalCode: '01234',
        address: '서울 주소',
        addressDetail: '101호',
        isDefault: false,
    });
    const second = await mock.createAddress({
        addressName: '회사',
        recipientName: '홍길동',
        recipientPhone: '01012345678',
        postalCode: '06236',
        address: '회사 주소',
        addressDetail: '',
        isDefault: false,
    });
    assert.equal(first.isDefault, true);
    assert.equal(first.recipientPhone, '01012345678');
    assert.equal(second.addressDetail, null);

    await mock.setDefaultAddress(second.addressId);
    assert.equal((await mock.getAddresses())[0].addressId, second.addressId);
    await mock.updateAddress(first.addressId, { addressDetail: null });
    assert.equal((await mock.getAddress(first.addressId)).addressDetail, null);
    await mock.deleteAddress(second.addressId);
    assert.equal((await mock.getAddresses())[0].isDefault, true);

    const saved = JSON.stringify([...persistent.values()]);
    assert.equal(saved.includes('홍길동'), false);
    await mock.logout();
    await mock.login({ email: 'admin@example.com', password: 'test' });
    assert.deepEqual(await mock.getAddresses(), []);
});
