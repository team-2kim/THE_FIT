let pendingCatalogActivation = null;

export function registerCatalogActivation(handler) {
    const activation = { handler };
    pendingCatalogActivation = activation;

    return () => {
        if (pendingCatalogActivation === activation) pendingCatalogActivation = null;
    };
}

export function resolveCatalogActivation(position) {
    const activation = pendingCatalogActivation;
    if (!activation) return Promise.resolve(false);

    pendingCatalogActivation = null;
    const savedPosition = position ? { ...position } : null;
    return Promise.resolve(activation.handler(savedPosition)).then(() => true);
}
