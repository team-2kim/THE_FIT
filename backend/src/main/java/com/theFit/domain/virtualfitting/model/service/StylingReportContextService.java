package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.bodyprofile.model.dao.BodyProfileDao;
import com.theFit.domain.bodyprofile.model.dto.BodyProfile;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.StylingReportDao;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class StylingReportContextService {
    private final VirtualFittingDao virtualFittingDao;
    private final StylingReportDao stylingReportDao;
    private final BodyProfileDao bodyProfileDao;
    private final JsonMapper jsonMapper;

    @Transactional(readOnly = true)
    public StylingReportContext load(Long fittingId) {
        VirtualFittingRecord fitting = virtualFittingDao.findById(fittingId);
        if (fitting == null) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND);
        }
        if (!"COMPLETED".equals(fitting.getStatus())
                || fitting.getResultImageKey() == null || fitting.getResultImageKey().isBlank()) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_COMPLETED);
        }

        BodyProfile profile = bodyProfileDao.findByMemberId(fitting.getMemberId());
        if (profile == null) {
            throw new BusinessException(VirtualFittingErrorCode.BODY_PROFILE_NOT_FOUND);
        }
        if (!"COMPLETED".equals(profile.getAnalysisStatus())) {
            throw new BusinessException(VirtualFittingErrorCode.BODY_PROFILE_NOT_READY);
        }
        StylingReportAiRequest.BodyProfile aiProfile = toAiProfile(profile);

        List<VirtualFittingProduct> fittingProducts =
                stylingReportDao.findProductsForReport(fittingId);
        if (fittingProducts == null || fittingProducts.isEmpty() || fittingProducts.size() > 4) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_PRODUCT_DATA);
        }
        List<StylingReportAiRequest.Product> products = new ArrayList<>(fittingProducts.size());
        for (VirtualFittingProduct product : fittingProducts) {
            if (product.getProductId() == null || blank(product.getProductName())
                    || blank(product.getCategoryCode()) || blank(product.getStyleCode())) {
                throw new BusinessException(VirtualFittingErrorCode.INVALID_PRODUCT_DATA);
            }
            products.add(new StylingReportAiRequest.Product(
                    product.getProductId(),
                    product.getProductName(),
                    product.getCategoryCode(),
                    product.getStyleCode(),
                    product.getDescription(),
                    product.getFit(),
                    product.getLength(),
                    product.getNeckline(),
                    product.getMaterial()
            ));
        }
        return new StylingReportContext(
                fittingId, fitting.getMemberId(), fitting.getResultImageKey(), aiProfile, List.copyOf(products)
        );
    }

    private StylingReportAiRequest.BodyProfile toAiProfile(BodyProfile profile) {
        if (blank(profile.getClassificationVersion()) || blank(profile.getAnalysisText())) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
        }
        boolean undetermined = profile.getBodyType() == null || profile.getHoldReason() != null;
        String classificationStatus = undetermined ? "UNDETERMINED" : "DETERMINED";
        List<String> bodyTags = parseBodyTags(profile.getBodyTags(), undetermined);
        String bodyType = profile.getBodyType();
        if (undetermined) {
            if (!bodyTags.isEmpty()) {
                throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
            }
            bodyType = null;
        } else if (!Set.of("STRAIGHT", "WAVE", "NATURAL").contains(bodyType)) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
        }
        return new StylingReportAiRequest.BodyProfile(
                profile.getClassificationVersion(),
                classificationStatus,
                bodyType,
                bodyTags,
                profile.getAnalysisText()
        );
    }

    private List<String> parseBodyTags(String json, boolean undetermined) {
        if (json == null || json.isBlank()) {
            if (undetermined) return List.of();
            throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
        }
        try {
            JsonNode tags = jsonMapper.readTree(json);
            if (!tags.isArray()) throw new IllegalArgumentException();
            List<String> result = new ArrayList<>();
            for (JsonNode tag : tags) {
                if (!tag.isString() || blank(tag.asString())) throw new IllegalArgumentException();
                result.add(tag.asString());
            }
            return List.copyOf(result);
        } catch (RuntimeException exception) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
