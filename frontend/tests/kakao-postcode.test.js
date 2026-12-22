import test from 'node:test';
import assert from 'node:assert/strict';

test('Kakao postcode script is loaded once and failed loading can be retried', async () => {
    const previousWindow = globalThis.window;
    const previousDocument = globalThis.document;
    const appended = [];

    class FakeScript {
        constructor() {
            this.listeners = new Map();
            this.parentNode = null;
            this.removed = false;
        }
        addEventListener(name, listener) {
            this.listeners.set(name, listener);
        }
        removeEventListener(name) {
            this.listeners.delete(name);
        }
        remove() {
            this.removed = true;
            this.parentNode = null;
        }
        dispatch(name) {
            this.listeners.get(name)?.();
        }
    }

    globalThis.window = {};
    globalThis.document = {
        querySelector: () => null,
        createElement: () => new FakeScript(),
        head: {
            append(script) {
                script.parentNode = this;
                appended.push(script);
            },
        },
    };

    try {
        const { KAKAO_POSTCODE_SCRIPT, loadKakaoPostcode } =
            await import('../src/kakao-postcode.js?address-script-test');
        const first = loadKakaoPostcode();
        const second = loadKakaoPostcode();
        assert.equal(first, second);
        assert.equal(appended.length, 1);
        assert.equal(appended[0].src, KAKAO_POSTCODE_SCRIPT);

        window.kakao = { Postcode: function Postcode() {} };
        appended[0].dispatch('load');
        assert.equal(await first, window.kakao.Postcode);

        const failedModule = await import('../src/kakao-postcode.js?address-script-retry-test');
        window.kakao = undefined;
        const failed = failedModule.loadKakaoPostcode();
        appended[1].dispatch('error');
        await assert.rejects(failed, /주소를 직접 입력/);
        assert.equal(appended[1].removed, true);

        const retry = failedModule.loadKakaoPostcode();
        assert.equal(appended.length, 3);
        window.kakao = { Postcode: function RetriedPostcode() {} };
        appended[2].dispatch('load');
        assert.equal(await retry, window.kakao.Postcode);
    } finally {
        globalThis.window = previousWindow;
        globalThis.document = previousDocument;
    }
});
