import test from 'node:test';
import assert from 'node:assert/strict';
import { getPhotoSample, getSampleModel, isSampleModelUrl } from '../src/api/photo-domain.js';

test('sample models map to the three supported body types', () => {
    for (const [type, filename] of [
        ['STRAIGHT', 'straight-model.png'],
        ['WAVE', 'wave-model.png'],
        ['NATURAL', 'natural-model.png'],
    ]) {
        assert.equal(getSampleModel({ bodyType: type }).src, `/images/${filename}`);
    }
});

test('effective fitting body type takes priority over the analysis body type', () => {
    assert.equal(
        getSampleModel({ fittingBodyType: 'WAVE', bodyType: 'STRAIGHT' }).filename,
        'wave-model.png',
    );
});

test('no sample is selected without a known body type', () => {
    for (const profile of [
        null,
        {},
        { candidateBodyTypes: ['WAVE', 'NATURAL'] },
        { bodyType: 'UNKNOWN' },
    ]) {
        assert.equal(getSampleModel(profile), null);
    }
});

test('sample is shown only when no photo is registered or selected', () => {
    const profile = { bodyType: 'NATURAL' };
    assert.equal(getPhotoSample({ profile }).filename, 'natural-model.png');
    assert.equal(getPhotoSample({ profile, preview: 'blob:preview' }), null);
    assert.equal(getPhotoSample({ profile, photoUrl: 'blob:registered' }), null);
    assert.equal(getPhotoSample({ profile, photo: { imageId: 1 } }), null);
});

test('only the supported sample URLs can be used as a fitting result original', () => {
    assert.equal(isSampleModelUrl('/images/wave-model.png'), true);
    assert.equal(isSampleModelUrl('/images/unknown-model.png'), false);
    assert.equal(isSampleModelUrl('/api/members/me/images/active/content?imageId=1'), false);
    assert.equal(isSampleModelUrl(null), false);
});
