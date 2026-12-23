export function shouldShowBackToTop(scrollY, threshold = 400) {
    return Number.isFinite(Number(scrollY)) && Number(scrollY) >= threshold;
}
