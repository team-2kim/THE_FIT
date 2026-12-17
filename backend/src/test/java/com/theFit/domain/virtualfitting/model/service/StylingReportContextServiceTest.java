package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.bodyprofile.model.dao.BodyProfileDao;
import com.theFit.domain.bodyprofile.model.dto.BodyProfile;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.StylingReportDao;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StylingReportContextServiceTest {
    private VirtualFittingDao fittingDao;
    private StylingReportDao reportDao;
    private BodyProfileDao profileDao;
    private StylingReportContextService service;

    @BeforeEach
    void setUp() {
        fittingDao = mock(VirtualFittingDao.class);
        reportDao = mock(StylingReportDao.class);
        profileDao = mock(BodyProfileDao.class);
        service = new StylingReportContextService(
                fittingDao, reportDao, profileDao, JsonMapper.builder().build()
        );
        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setFittingId(501L);
        fitting.setMemberId(7L);
        fitting.setStatus("COMPLETED");
        fitting.setResultImageKey("virtual-fittings/7/result.jpg");
        when(fittingDao.findById(501L)).thenReturn(fitting);
        when(profileDao.findByMemberId(7L)).thenReturn(profile("STRAIGHT", null, "[\"DEFINED_WAIST\"]"));
        when(reportDao.findProductsForReport(501L)).thenReturn(List.of(product()));
    }

    @Test
    void buildsPersonalizedContextWithProductAttributesInDisplayOrder() {
        StylingReportContext context = service.load(501L);
        assertEquals("DETERMINED", context.bodyProfile().classificationStatus());
        assertEquals("STRAIGHT", context.bodyProfile().bodyType());
        assertEquals(List.of("DEFINED_WAIST"), context.bodyProfile().bodyTags());
        assertEquals("CASUAL", context.products().getFirst().styleCode());
        assertEquals("REGULAR", context.products().getFirst().fit());
        assertEquals("SOFT COTTON", context.products().getFirst().material());
    }

    @Test
    void sendsGeneralContextForUndeterminedProfileWithoutInventingBodyData() {
        when(profileDao.findByMemberId(7L)).thenReturn(profile(null, "INSUFFICIENT_EVIDENCE", "[]"));
        StylingReportContext context = service.load(501L);
        assertEquals("UNDETERMINED", context.bodyProfile().classificationStatus());
        assertNull(context.bodyProfile().bodyType());
        assertEquals(List.of(), context.bodyProfile().bodyTags());
    }

    @Test
    void rejectsUndeterminedProfileWithTagsAndMissingProfile() {
        when(profileDao.findByMemberId(7L)).thenReturn(profile(null, "INSUFFICIENT_EVIDENCE", "[\"TAG\"]"));
        assertCode(VirtualFittingErrorCode.INVALID_BODY_PROFILE, () -> service.load(501L));
        when(profileDao.findByMemberId(7L)).thenReturn(null);
        assertCode(VirtualFittingErrorCode.BODY_PROFILE_NOT_FOUND, () -> service.load(501L));
    }

    @Test
    void rejectsUnfinishedFittingAndInvalidProductData() {
        when(fittingDao.findById(999L)).thenReturn(null);
        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND, () -> service.load(999L));
        when(reportDao.findProductsForReport(501L)).thenReturn(List.of());
        assertCode(VirtualFittingErrorCode.INVALID_PRODUCT_DATA, () -> service.load(501L));
    }

    private static BodyProfile profile(String bodyType, String holdReason, String tags) {
        BodyProfile profile = new BodyProfile();
        profile.setMemberId(7L);
        profile.setAnalysisStatus("COMPLETED");
        profile.setClassificationVersion("BODY_RULE_V2");
        profile.setAnalysisText("체형 분석 설명");
        profile.setBodyType(bodyType);
        profile.setHoldReason(holdReason);
        profile.setBodyTags(tags);
        return profile;
    }

    private static VirtualFittingProduct product() {
        VirtualFittingProduct product = new VirtualFittingProduct();
        product.setProductId(101L);
        product.setProductName("베이직 셔츠");
        product.setCategoryCode("SHIRT_BLOUSE");
        product.setStyleCode("CASUAL");
        product.setDescription("기본 셔츠");
        product.setFit("REGULAR");
        product.setLength("STANDARD");
        product.setNeckline("COLLAR");
        product.setMaterial("SOFT COTTON");
        return product;
    }

    private static void assertCode(VirtualFittingErrorCode expected, Runnable action) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expected.getCode(), exception.getErrorCode().getCode());
    }
}
