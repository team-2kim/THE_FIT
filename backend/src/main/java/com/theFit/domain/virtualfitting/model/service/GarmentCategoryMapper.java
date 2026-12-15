package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.global.exception.BusinessException;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

@Component
public class GarmentCategoryMapper {

    private static final Map<String, GarmentCategory> CATEGORY_MAPPING = Map.ofEntries(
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

    public GarmentCategory map(String categoryCode) {
        if (categoryCode == null || categoryCode.isBlank()) {
            throw unsupportedCategory();
        }

        GarmentCategory garmentCategory = CATEGORY_MAPPING.get(
                categoryCode.trim().toUpperCase(Locale.ROOT)
        );

        if (garmentCategory == null) {
            throw unsupportedCategory();
        }

        return garmentCategory;
    }

    private BusinessException unsupportedCategory() {
        return new BusinessException(
                VirtualFittingErrorCode.UNSUPPORTED_GARMENT_CATEGORY
        );
    }
}
