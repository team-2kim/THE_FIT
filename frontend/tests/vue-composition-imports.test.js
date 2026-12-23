import test from 'node:test';
import assert from 'node:assert/strict';
import { readdir, readFile } from 'node:fs/promises';
import { join } from 'node:path';

const compositionApis = [
    'computed',
    'customRef',
    'effectScope',
    'getCurrentInstance',
    'inject',
    'nextTick',
    'onActivated',
    'onBeforeMount',
    'onBeforeUnmount',
    'onDeactivated',
    'onMounted',
    'onUnmounted',
    'onUpdated',
    'provide',
    'reactive',
    'readonly',
    'ref',
    'shallowReactive',
    'shallowReadonly',
    'shallowRef',
    'toRaw',
    'toRef',
    'toRefs',
    'triggerRef',
    'watch',
    'watchEffect',
    'watchPostEffect',
    'watchSyncEffect',
];

async function vueFiles(directory) {
    const entries = await readdir(directory, { withFileTypes: true });
    const nested = await Promise.all(
        entries.map((entry) => {
            const path = join(directory, entry.name);
            return entry.isDirectory() ? vueFiles(path) : entry.name.endsWith('.vue') ? [path] : [];
        }),
    );
    return nested.flat();
}

test('Vue SFCs import every Composition API function used in their script blocks', async () => {
    const files = await vueFiles(new URL('../src', import.meta.url).pathname);
    const failures = [];

    for (const file of files) {
        const source = await readFile(file, 'utf8');
        const scripts = [...source.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/g)].map(
            (match) => match[1],
        );

        for (const script of scripts) {
            const vueImport = script.match(/import\s*\{([^}]*)\}\s*from\s*['"]vue['"]/);
            const imported = new Set(
                (vueImport?.[1] || '')
                    .split(',')
                    .map((item) =>
                        item
                            .trim()
                            .split(/\s+as\s+/)
                            .at(-1),
                    )
                    .filter(Boolean),
            );
            for (const api of compositionApis) {
                const used = new RegExp(`(?<![.\\w$])${api}\\s*\\(`).test(script);
                if (used && !imported.has(api)) {
                    failures.push(
                        `${file.split('/src/').at(-1)} uses ${api}() without importing it from vue`,
                    );
                }
            }
        }
    }

    assert.deepEqual(failures, []);
});
