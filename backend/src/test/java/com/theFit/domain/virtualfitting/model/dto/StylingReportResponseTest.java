package com.theFit.domain.virtualfitting.model.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StylingReportResponseTest {
    @Test
    void mapsPersistedJsonFieldsToCompletedResponse() {
        StylingReportRecord record = new StylingReportRecord();
        record.setFittingId(501L);
        record.setStatus("COMPLETED");
        record.setAnalysisType("PERSONALIZED");
        record.setSummary("전체 요약");
        record.setProductAnalyses("[{\"productId\":101,\"suitabilityReason\":\"잘 어울립니다\",\"designElements\":[\"색상\"],\"considerations\":[]}]");
        record.setStylingTips("[\"밝은 톤과 조합하세요\"]");
        record.setAlternativeSuggestions("[\"다른 셔츠\"]");
        record.setReportVersion("STYLING_REPORT_V1");
        record.setModelVersion("MODEL_V1");

        StylingReportResponse response = StylingReportResponse.from(record, JsonMapper.builder().build());

        assertEquals("PERSONALIZED", response.analysisType());
        assertEquals("잘 어울립니다", response.productAnalyses().getFirst().suitabilityReason());
        assertEquals("색상", response.productAnalyses().getFirst().designElements().getFirst());
        assertEquals("밝은 톤과 조합하세요", response.stylingTips().getFirst());
        assertEquals("다른 셔츠", response.alternativeSuggestions().getFirst());
        assertEquals("MODEL_V1", response.modelVersion());
    }

    @Test
    void returnsNullResultSectionsWhileStillPending() {
        StylingReportRecord record = new StylingReportRecord();
        record.setFittingId(501L);
        record.setStatus("PENDING");

        StylingReportResponse response = StylingReportResponse.from(record, JsonMapper.builder().build());

        assertNull(response.summary());
        assertNull(response.productAnalyses());
        assertNull(response.stylingTips());
        assertNull(response.alternativeSuggestions());
    }
}
