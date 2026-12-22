import test from 'node:test';
import assert from 'node:assert/strict';
import {
    DELIVERY_STATUS_LABELS,
    formatOrderDate,
    formatOrderWon,
    maskPhone,
    orderStatusLabel,
    paymentStatusLabel,
    deliverySteps,
} from '../src/api/order-history-domain.js';

test('Korean order and delivery status labels reflect delivery stage', () => {
    assert.equal(orderStatusLabel('PAID', 'SHIPPING'), '배송 중');
    assert.equal(orderStatusLabel('PAYMENT_PROCESSING'), '결제 확인 중');
    assert.equal(DELIVERY_STATUS_LABELS.DELIVERED, '배송 완료');
    assert.equal(paymentStatusLabel('UNKNOWN'), '결제 확인 중');
});

test('order money and UTC timestamps are formatted for Korean users', () => {
    assert.equal(formatOrderWon(421040), '421,040원');
    assert.match(formatOrderDate('2026-12-22T05:35:00Z'), /2026\. 12\. 22\./);
    assert.equal(formatOrderDate(null), '—');
});

test('delivery progress omits canceled and failed orders and marks completed steps', () => {
    const steps = deliverySteps({ orderStatus: 'PAID', deliveryStatus: 'SHIPPING' });
    assert.deepEqual(
        steps.map((step) => step.active),
        [true, true, true, false],
    );
    assert.deepEqual(deliverySteps({ orderStatus: 'EXPIRED' }), []);
});

test('recipient phone is masked in order details', () => {
    assert.equal(maskPhone('01012345678'), '010-****-5678');
    assert.equal(maskPhone('02-1234-5678'), '02-****-5678');
});
