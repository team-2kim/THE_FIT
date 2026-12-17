package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.Data;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.ProductAnalysis;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.StylingReportDao;
import com.theFit.domain.virtualfitting.model.dto.StylingReportWorkItem;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StylingReportStateServiceTest {
    @Test
    void claimsUsingReportAndRequestIdentity() {
        StylingReportDao dao = mock(StylingReportDao.class);
        StylingReportStateService service = new StylingReportStateService(dao, JsonMapper.builder().build());
        StylingReportWorkItem item = new StylingReportWorkItem(71L, 501L, "request-1");
        when(dao.claimPending(71L, "request-1")).thenReturn(1);
        assertTrue(service.claim(item));
    }

    @Test
    void persistsAllGeneratedSectionsAndVersionsConditionally() {
        StylingReportDao dao = mock(StylingReportDao.class);
        StylingReportStateService service = new StylingReportStateService(dao, JsonMapper.builder().build());
        StylingReportWorkItem item = new StylingReportWorkItem(71L, 501L, "request-1");
        Data data = new Data("request-1", 501L, "STYLING_REPORT_V1", "GENERAL", "summary",
                List.of(new ProductAnalysis(101L, "reason", List.of("color"), List.of("fit"))),
                List.of("tip"), List.of("alternative"), "MODEL_V2");
        when(dao.complete(org.mockito.ArgumentMatchers.any())).thenReturn(1);

        assertTrue(service.complete(item, data));

        var record = org.mockito.ArgumentCaptor.forClass(
                com.theFit.domain.virtualfitting.model.dto.StylingReportRecord.class
        );
        verify(dao).complete(record.capture());
        assertTrue(record.getValue().getProductAnalyses().contains("suitabilityReason"));
        assertTrue(record.getValue().getStylingTips().contains("tip"));
        assertTrue(record.getValue().getAlternativeSuggestions().contains("alternative"));
        assertTrue(record.getValue().getReportVersion().equals("STYLING_REPORT_V1"));
    }

    @Test
    void staleRecoveryMarksOnlyProcessingReportsFailed() {
        StylingReportDao dao = mock(StylingReportDao.class);
        StylingReportStateService service = new StylingReportStateService(dao, JsonMapper.builder().build());
        when(dao.failStale(20, "STYLING_REPORT_FAILED")).thenReturn(2);
        assertTrue(service.failStale(20) == 2);
        verify(dao).failStale(20, VirtualFittingErrorCode.STYLING_REPORT_FAILED.getCode());
    }
}
