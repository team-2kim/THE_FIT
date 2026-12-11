export function selectItem(items, p) {
    return items.some((x) => x.productId === p.productId)
        ? items.filter((x) => x.productId !== p.productId)
        : [...items.filter((x) => x.categoryId !== p.categoryId), p];
}
export function makeResult(items, originalUrl) {
    return {
        id: Date.now(),
        items: JSON.parse(JSON.stringify(items)),
        originalUrl,
        imageUrl: '/images/model.jpg',
        mock: true,
        saved: false,
        createdAt: new Date().toISOString(),
        report: '화면 확인용 샘플 설명입니다. 선택한 상품의 핏과 기장을 비교하는 UI이며 실제 AI 체형·착장 분석 결과가 아닙니다.',
    };
}
export function cartTotal(lines) {
    return lines.filter((x) => x.checked).reduce((n, x) => n + x.price * x.qty, 0);
}
