package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GarmentCombinationValidatorTest {
    private final GarmentCombinationValidator validator = new GarmentCombinationValidator();

    @Test
    void acceptsSingleGarment() {
        validator.validate(List.of(1L), List.of(GarmentCategory.TOP));
    }

    @Test
    void acceptsMaximumFourSupportedCombination() {
        validator.validate(
                List.of(1L, 2L, 3L, 4L),
                List.of(GarmentCategory.TOP, GarmentCategory.BOTTOM,
                        GarmentCategory.OUTER, GarmentCategory.SHOES)
        );
    }

    @Test
    void acceptsDressWithOuterAndShoes() {
        validator.validate(
                List.of(1L, 2L, 3L),
                List.of(GarmentCategory.DRESS, GarmentCategory.OUTER, GarmentCategory.SHOES)
        );
    }

    @Test
    void rejectsDressWithTop() {
        assertInvalid(List.of(1L, 2L), List.of(GarmentCategory.DRESS, GarmentCategory.TOP));
    }

    @Test
    void rejectsDressWithBottom() {
        assertInvalid(List.of(1L, 2L), List.of(GarmentCategory.DRESS, GarmentCategory.BOTTOM));
    }

    @Test
    void rejectsDuplicateAiCategoryEvenWhenDatabaseCategoriesDiffer() {
        assertInvalid(List.of(1L, 2L), List.of(GarmentCategory.TOP, GarmentCategory.TOP));
    }

    @Test
    void rejectsEmptyOverFourAndDuplicateProductIds() {
        assertInvalid(List.of(), List.of());
        assertInvalid(List.of(1L, 2L, 3L, 4L, 5L), List.of(
                GarmentCategory.TOP, GarmentCategory.BOTTOM, GarmentCategory.OUTER,
                GarmentCategory.SHOES, GarmentCategory.DRESS));
        assertInvalid(List.of(1L, 1L), List.of(GarmentCategory.TOP, GarmentCategory.BOTTOM));
    }

    private void assertInvalid(List<Long> ids, List<GarmentCategory> categories) {
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> validator.validate(ids, categories)
        );
        assertEquals(VirtualFittingErrorCode.INVALID_GARMENT_COMBINATION,
                exception.getErrorCode());
    }
}
