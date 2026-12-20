const bodyModels = {
    STRAIGHT: { filename: 'straight-model.png', label: '스트레이트' },
    WAVE: { filename: 'wave-model.png', label: '웨이브' },
    NATURAL: { filename: 'natural-model.png', label: '내추럴' },
};

export function getSampleModel(profile) {
    const type = profile?.fittingBodyType || profile?.bodyType;
    if (!Object.hasOwn(bodyModels, type)) return null;

    const model = bodyModels[type];
    return { ...model, src: `/images/${model.filename}` };
}

export function getPhotoSample({ profile, photo, photoUrl, preview }) {
    return photo || photoUrl || preview ? null : getSampleModel(profile);
}

export function isSampleModelUrl(url) {
    return Object.values(bodyModels).some((model) => url === `/images/${model.filename}`);
}
