package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.global.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
public class GarmentCombinationValidator {

    public void validate(List<Long> productIds, List<GarmentCategory> categories) {
        if (productIds == null || categories == null
                || productIds.isEmpty() || productIds.size() > 4
                || productIds.size() != categories.size()
                || new HashSet<>(productIds).size() != productIds.size()) {
            throw invalidCombination();
        }

        Set<GarmentCategory> uniqueCategories = new HashSet<>(categories);
        if (uniqueCategories.size() != categories.size()
                || (uniqueCategories.contains(GarmentCategory.DRESS)
                && (uniqueCategories.contains(GarmentCategory.TOP)
                || uniqueCategories.contains(GarmentCategory.BOTTOM)))) {
            throw invalidCombination();
        }
    }

    private BusinessException invalidCombination() {
        return new BusinessException(
                VirtualFittingErrorCode.INVALID_GARMENT_COMBINATION
        );
    }
}
