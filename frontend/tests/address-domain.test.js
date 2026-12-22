import test from 'node:test';
import assert from 'node:assert/strict';

import {
    formatAddressPhoneInput,
    mapKakaoPostcodeResult,
    normalizeAddressPhone,
    sortAddresses,
    validateAddressForm,
} from '../src/address-domain.js';

test('phone input supports mobile and local telephone formats and normalizes for API use', () => {
    assert.equal(formatAddressPhoneInput('01012345678'), '010-1234-5678');
    assert.equal(formatAddressPhoneInput('0212345678'), '02-1234-5678');
    assert.equal(formatAddressPhoneInput('0311234567'), '031-123-4567');
    assert.equal(normalizeAddressPhone(' 010-1234-5678 '), '01012345678');
});

test('address validation requires five numeric postal digits and a supported Korean phone', () => {
    const form = {
        addressName: ' 집 ',
        recipientName: '홍길동',
        recipientPhone: '010-1234-5678',
        postalCode: '01234',
        address: '서울 주소',
        addressDetail: '',
    };
    assert.deepEqual(validateAddressForm(form), {});
    assert.deepEqual(Object.keys(validateAddressForm({ ...form, postalCode: '1234' })), [
        'postalCode',
    ]);
    assert.deepEqual(Object.keys(validateAddressForm({ ...form, recipientPhone: '12345' })), [
        'recipientPhone',
    ]);
});

test('Kakao postcode selection maps road and lot addresses and appends building reference', () => {
    assert.deepEqual(
        mapKakaoPostcodeResult({
            zonecode: '01234',
            userSelectedType: 'R',
            roadAddress: '서울 주소',
            jibunAddress: '서울 지번',
            bname: '역삼동',
            buildingName: '더핏빌딩',
            apartment: 'Y',
        }),
        { postalCode: '01234', address: '서울 주소 (역삼동, 더핏빌딩)' },
    );
    assert.deepEqual(
        mapKakaoPostcodeResult({
            zonecode: '06236',
            userSelectedType: 'J',
            roadAddress: '서울 도로명',
            jibunAddress: '서울 지번',
            buildingName: '상가',
            apartment: 'N',
        }),
        { postalCode: '06236', address: '서울 지번' },
    );
});

test('addresses sort default first and then by descending address id', () => {
    assert.deepEqual(
        sortAddresses([
            { addressId: 2, isDefault: false },
            { addressId: 1, isDefault: true },
            { addressId: 3, isDefault: false },
        ]).map((address) => address.addressId),
        [1, 3, 2],
    );
});
