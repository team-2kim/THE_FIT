import test from 'node:test';
import assert from 'node:assert/strict';
import { ANONYMOUS } from '@tosspayments/tosspayments-sdk';
import { openTossPaymentWindow } from '../src/toss-payment-window.js';

test('payment window SDK uses an API individual test key and anonymous customer mode', async () => {
    const seen = {};
    const expected = {
        method: 'CARD',
        orderId: 'TFPG_server',
        amount: { currency: 'KRW', value: 1000 },
    };
    const result = await openTossPaymentWindow(expected, {
        clientKey: 'test_ck_frontend',
        loadSdk: async (clientKey) => {
            seen.clientKey = clientKey;
            return {
                payment: (options) => {
                    seen.customerKey = options.customerKey;
                    return {
                        requestPayment: async (params) => {
                            seen.params = params;
                            return 'redirect';
                        },
                    };
                },
            };
        },
    });
    assert.equal(result, 'redirect');
    assert.equal(seen.clientKey, 'test_ck_frontend');
    assert.equal(seen.customerKey, ANONYMOUS);
    assert.equal(seen.params, expected);
});

test('live and non-API-individual client keys are rejected before loading the SDK', async () => {
    let loaded = false;
    const loadSdk = async () => {
        loaded = true;
    };
    await assert.rejects(() =>
        openTossPaymentWindow({}, { clientKey: 'live_ck_private', loadSdk }),
    );
    await assert.rejects(() =>
        openTossPaymentWindow({}, { clientKey: 'test_gck_checkout', loadSdk }),
    );
    assert.equal(loaded, false);
});
