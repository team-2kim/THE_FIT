import { ANONYMOUS, loadTossPayments } from '@tosspayments/tosspayments-sdk';

export async function openTossPaymentWindow(params, options = {}) {
    const clientKey = options.clientKey ?? import.meta.env?.VITE_TOSS_CLIENT_KEY;
    if (!clientKey || !clientKey.startsWith('test_ck_')) {
        throw new Error('테스트용 토스 클라이언트 키를 설정해 주세요.');
    }

    const loadSdk = options.loadSdk || loadTossPayments;
    const tossPayments = await loadSdk(clientKey);
    const payment = tossPayments.payment({ customerKey: ANONYMOUS });
    return payment.requestPayment(params);
}
