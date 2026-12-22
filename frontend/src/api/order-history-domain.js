export const ORDER_STATUS_LABELS = {
    PENDING_PAYMENT: '결제 대기',
    PAYMENT_PROCESSING: '결제 확인 중',
    PAID: '결제 완료',
    PAYMENT_FAILED: '결제 실패',
    EXPIRED: '결제 만료',
    PREPARING: '배송 준비',
    SHIPPING: '배송 중',
    DELIVERED: '배송 완료',
    CANCEL_PENDING: '취소 진행',
    CANCELED: '취소 완료',
};

export const DELIVERY_STATUS_LABELS = {
    PREPARING: '배송 준비',
    SHIPPING: '배송 중',
    DELIVERED: '배송 완료',
};

export const PAYMENT_STATUS_LABELS = {
    READY: '결제 대기',
    PROCESSING: '결제 확인 중',
    UNKNOWN: '결제 확인 중',
    DONE: '결제 완료',
    FAILED: '결제 실패',
    EXPIRED: '결제 만료',
    CANCELED: '결제 취소',
};

export function orderStatusLabel(status, deliveryStatus) {
    if (status === 'PAID' && deliveryStatus)
        return DELIVERY_STATUS_LABELS[deliveryStatus] || '결제 완료';
    return ORDER_STATUS_LABELS[status] || '주문 상태 확인 중';
}

export function paymentStatusLabel(status) {
    return PAYMENT_STATUS_LABELS[status] || '결제 정보 없음';
}

export function formatOrderDate(value, withTime = true) {
    if (!value) return '—';
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return '—';
    return new Intl.DateTimeFormat('ko-KR', {
        timeZone: 'Asia/Seoul',
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        ...(withTime ? { hour: '2-digit', minute: '2-digit' } : {}),
    }).format(date);
}

export function formatOrderWon(value) {
    return `${Number(value || 0).toLocaleString('ko-KR')}원`;
}

export function maskPhone(value) {
    const phone = String(value || '');
    if (phone.length < 8) return phone;
    if (phone.startsWith('02')) return phone.replace(/^(02)-?(\d{2,4})-?(\d{4})$/, '$1-****-$3');
    return phone.replace(/^(\d{3})-?(\d{3,4})-?(\d{4})$/, '$1-****-$3');
}

export function deliverySteps(order) {
    if (
        !order ||
        ['PAYMENT_FAILED', 'EXPIRED', 'CANCELED', 'CANCEL_PENDING'].includes(order.orderStatus)
    ) {
        return [];
    }
    if (order.orderStatus === 'PENDING_PAYMENT' || order.orderStatus === 'PAYMENT_PROCESSING') {
        return [{ key: 'PAID', label: '결제 완료', active: false }];
    }
    const current = { PREPARING: 1, SHIPPING: 2, DELIVERED: 3 }[order.deliveryStatus] ?? 0;
    return [
        { key: 'PAID', label: '결제 완료', active: true },
        { key: 'PREPARING', label: '배송 준비', active: current >= 1 },
        { key: 'SHIPPING', label: '배송 중', active: current >= 2 },
        { key: 'DELIVERED', label: '배송 완료', active: current >= 3 },
    ];
}
