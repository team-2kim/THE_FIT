export const CANCELLATION_REASONS = [
    '단순 변심',
    '상품 또는 옵션 변경',
    '배송지 변경',
    '주문 실수',
    '다른 결제수단 사용',
    '기타',
];

export function cancellationReasonMessage(order) {
    return order?.orderStatus === 'PENDING_PAYMENT'
        ? '결제 전 주문으로 별도 환불은 발생하지 않습니다.'
        : '결제하신 금액 전액의 취소를 요청합니다. 결제수단에 따라 환불 반영 시점이 다를 수 있습니다.';
}

export function cancellationStatusLabel(status) {
    return (
        {
            PROCESSING: '취소 처리 중',
            UNKNOWN: '취소 결과 확인 중',
            COMPLETED: '취소 완료',
            FAILED: '취소 실패',
        }[status] || ''
    );
}

export function cancellationCanRetry(status) {
    return status === 'FAILED';
}
