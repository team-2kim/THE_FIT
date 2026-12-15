package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.global.exception.BusinessException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GarmentCategoryMapperTest {

    private final GarmentCategoryMapper mapper = new GarmentCategoryMapper();

    @Test
    @DisplayName("V4 카테고리 코드를 AI 가상 피팅 분류로 매핑")
    void mapSeededCategoryCodes() {
        Map<String, GarmentCategory> expected = Map.ofEntries(
                Map.entry("TOP", GarmentCategory.TOP),
                Map.entry("T_SHIRT", GarmentCategory.TOP),
                Map.entry("SHIRT_BLOUSE", GarmentCategory.TOP),
                Map.entry("KNIT_SWEATER", GarmentCategory.TOP),
                Map.entry("SWEATSHIRT_HOODIE", GarmentCategory.TOP),
                Map.entry("OUTER", GarmentCategory.OUTER),
                Map.entry("JACKET_JUMPER", GarmentCategory.OUTER),
                Map.entry("COAT", GarmentCategory.OUTER),
                Map.entry("PADDED_OUTER", GarmentCategory.OUTER),
                Map.entry("CARDIGAN", GarmentCategory.OUTER),
                Map.entry("BOTTOM", GarmentCategory.BOTTOM),
                Map.entry("DENIM", GarmentCategory.BOTTOM),
                Map.entry("SLACKS", GarmentCategory.BOTTOM),
                Map.entry("COTTON_PANTS", GarmentCategory.BOTTOM),
                Map.entry("TRAINING_PANTS", GarmentCategory.BOTTOM),
                Map.entry("SHORTS", GarmentCategory.BOTTOM),
                Map.entry("SKIRT", GarmentCategory.BOTTOM),
                Map.entry("DRESS", GarmentCategory.DRESS),
                Map.entry("SHOES", GarmentCategory.SHOES),
                Map.entry("SNEAKERS", GarmentCategory.SHOES),
                Map.entry("DRESS_SHOES_LOAFERS", GarmentCategory.SHOES),
                Map.entry("BOOTS", GarmentCategory.SHOES),
                Map.entry("SANDALS_SLIPPERS", GarmentCategory.SHOES)
        );

        expected.forEach((categoryCode, garmentCategory) ->
                assertEquals(garmentCategory, mapper.map(categoryCode))
        );
    }

    @Test
    @DisplayName("스커트는 BOTTOM, 원피스는 DRESS로 구분")
    void mapDressAndSkirtSeparately() {
        assertEquals(GarmentCategory.BOTTOM, mapper.map("SKIRT"));
        assertEquals(GarmentCategory.DRESS, mapper.map("DRESS"));
    }

    @Test
    @DisplayName("상하위가 구분되지 않는 원피스/스커트 코드는 거부")
    void rejectAmbiguousDressSkirtRootCategory() {
        assertUnsupported("DRESS_SKIRT");
    }

    @Test
    @DisplayName("알 수 없는 카테고리 코드는 거부")
    void rejectUnknownCategory() {
        assertUnsupported("ACCESSORIES");
    }

    @Test
    @DisplayName("null 또는 공백 카테고리 코드는 거부")
    void rejectMissingCategory() {
        assertUnsupported(null);
        assertUnsupported(" ");
    }

    private void assertUnsupported(String categoryCode) {
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> mapper.map(categoryCode)
        );
        assertEquals(
                VirtualFittingErrorCode.UNSUPPORTED_GARMENT_CATEGORY,
                exception.getErrorCode()
        );
    }
}
