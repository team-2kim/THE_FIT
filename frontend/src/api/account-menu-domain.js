export function centeredMenuScrollLeft({
    currentScrollLeft,
    containerLeft,
    itemLeft,
    containerWidth,
    itemWidth,
    maxScrollLeft,
}) {
    const target =
        Number(currentScrollLeft || 0) +
        Number(itemLeft || 0) -
        Number(containerLeft || 0) -
        (Number(containerWidth || 0) - Number(itemWidth || 0)) / 2;

    return Math.max(0, Math.min(Number(maxScrollLeft || 0), target));
}
