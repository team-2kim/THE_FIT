export const KAKAO_POSTCODE_SCRIPT =
    'https://t1.kakaocdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js';

let scriptPromise = null;

export function loadKakaoPostcode() {
    if (globalThis.window?.kakao?.Postcode)
        return Promise.resolve(globalThis.window.kakao.Postcode);
    if (scriptPromise) return scriptPromise;

    scriptPromise = new Promise((resolve, reject) => {
        const script =
            document.querySelector(`script[src="${KAKAO_POSTCODE_SCRIPT}"]`) ||
            document.createElement('script');
        const created = !script.parentNode;
        script.src = KAKAO_POSTCODE_SCRIPT;
        script.async = true;

        const cleanup = () => {
            script.removeEventListener('load', onLoad);
            script.removeEventListener('error', onError);
        };
        const onLoad = () => {
            cleanup();
            const Postcode = globalThis.window?.kakao?.Postcode;
            if (Postcode) resolve(Postcode);
            else {
                script.remove();
                reject(new Error('우편번호 서비스를 불러오지 못했습니다.'));
            }
        };
        const onError = () => {
            cleanup();
            script.remove();
            reject(new Error('우편번호 서비스 연결에 실패했습니다. 주소를 직접 입력해 주세요.'));
        };

        script.addEventListener('load', onLoad, { once: true });
        script.addEventListener('error', onError, { once: true });
        if (created) document.head.append(script);
    }).catch((error) => {
        scriptPromise = null;
        throw error;
    });

    return scriptPromise;
}
