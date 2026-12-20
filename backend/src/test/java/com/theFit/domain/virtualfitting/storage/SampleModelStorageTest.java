package com.theFit.domain.virtualfitting.storage;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SampleModelStorageTest {
    @Test
    void allThreeModelsArePackagedAsPngResources() {
        SampleModelStorage storage = new SampleModelStorage();
        FittingImageValidator validator = new FittingImageValidator();
        for (String bodyType : List.of("STRAIGHT", "WAVE", "NATURAL")) {
            assertNotNull(SampleModelStorage.publicUrl(bodyType));
            assertEquals("image/png", validator.validate(storage.read(bodyType), "image/png"));
        }
    }
}
