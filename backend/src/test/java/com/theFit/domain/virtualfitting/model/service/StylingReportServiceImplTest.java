package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.StylingReportDao;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.StylingReportRecord;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StylingReportServiceImplTest {
    private VirtualFittingDao fittingDao;
    private StylingReportDao reportDao;
    private StylingReportContextService contextService;
    private StylingReportServiceImpl service;

    @BeforeEach
    void setUp() {
        fittingDao = mock(VirtualFittingDao.class);
        reportDao = mock(StylingReportDao.class);
        contextService = mock(StylingReportContextService.class);
        service = new StylingReportServiceImpl(
                fittingDao, reportDao, contextService, JsonMapper.builder().build()
        );
        when(fittingDao.findByMemberAndIdForUpdate(7L, 501L)).thenReturn(fitting("COMPLETED"));
        when(fittingDao.lockAdmissionGate()).thenReturn(1L);
        when(fittingDao.countActiveFittings()).thenReturn(0);
    }

    @Test
    void createsPendingReportWithRequestIdAfterPreflightValidation() {
        when(reportDao.findByFittingIdForUpdate(501L)).thenReturn(null);
        when(reportDao.insert(any(StylingReportRecord.class))).thenAnswer(invocation -> {
            StylingReportRecord inserted = invocation.getArgument(0);
            inserted.setReportId(71L);
            return 1;
        });
        when(reportDao.findByFittingId(501L)).thenAnswer(invocation -> {
            StylingReportRecord report = new StylingReportRecord();
            report.setFittingId(501L);
            report.setRequestId("e45bfa53-e7eb-4ab8-9d34-b8c66b64414b");
            report.setStatus("PENDING");
            report.setCreatedAt(LocalDateTime.parse("2026-12-16T10:00:00"));
            return report;
        });

        var response = service.create(7L, 501L);

        assertEquals(501L, response.fittingId());
        assertEquals("PENDING", response.status());
        assertNotNull(response.requestId());
        verify(contextService).load(501L);
        verify(fittingDao).lockAdmissionGate();
    }

    @Test
    void returnsExistingPendingRequestWithoutSubmittingAnotherJob() {
        StylingReportRecord pending = report("PENDING", "same-request-id");
        when(reportDao.findByFittingIdForUpdate(501L)).thenReturn(pending);

        var response = service.create(7L, 501L);

        assertEquals("same-request-id", response.requestId());
        verify(contextService, never()).load(501L);
        verify(fittingDao, never()).lockAdmissionGate();
        verify(reportDao, never()).insert(any());
    }

    @Test
    void returnsCompletedReportForReuse() {
        StylingReportRecord completed = report("COMPLETED", "completed-request-id");
        when(reportDao.findByFittingIdForUpdate(501L)).thenReturn(completed);

        var response = service.create(7L, 501L);

        assertEquals("COMPLETED", response.status());
        assertEquals("completed-request-id", response.requestId());
        verify(fittingDao, never()).lockAdmissionGate();
    }

    @Test
    void failedReportRetriesWithNewRequestId() {
        StylingReportRecord failed = report("FAILED", "old-request-id");
        when(reportDao.findByFittingIdForUpdate(501L)).thenReturn(failed);
        when(reportDao.retryFailed(eq(71L), org.mockito.ArgumentMatchers.argThat(id -> !"old-request-id".equals(id))))
                .thenReturn(1);
        when(reportDao.findByFittingId(501L)).thenAnswer(invocation -> {
            StylingReportRecord report = report("PENDING", "new-request-id");
            return report;
        });

        var response = service.create(7L, 501L);

        assertEquals("PENDING", response.status());
        assertEquals("new-request-id", response.requestId());
        verify(contextService).load(501L);
    }

    @Test
    void rejectsUnauthorizedAndIncompleteFittings() {
        when(fittingDao.findByMemberAndIdForUpdate(9L, 501L)).thenReturn(null);
        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND,
                () -> service.create(9L, 501L));

        when(fittingDao.findByMemberAndIdForUpdate(7L, 502L)).thenReturn(fitting("PROCESSING"));
        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_COMPLETED,
                () -> service.create(7L, 502L));
    }

    @Test
    void rejectsNewReportWhenSharedQueueIsFull() {
        when(reportDao.findByFittingIdForUpdate(501L)).thenReturn(null);
        when(fittingDao.countActiveFittings()).thenReturn(10);
        assertCode(VirtualFittingErrorCode.STYLING_REPORT_QUEUE_FULL,
                () -> service.create(7L, 501L));
        verify(reportDao, never()).insert(any());
    }

    @Test
    void getHidesOtherMembersAndMissingReports() {
        when(fittingDao.findByMemberAndId(9L, 501L)).thenReturn(null);
        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND,
                () -> service.get(9L, 501L));

        when(fittingDao.findByMemberAndId(7L, 501L)).thenReturn(fitting("COMPLETED"));
        when(reportDao.findByFittingId(501L)).thenReturn(null);
        assertCode(VirtualFittingErrorCode.STYLING_REPORT_NOT_FOUND,
                () -> service.get(7L, 501L));
    }

    private static VirtualFittingRecord fitting(String status) {
        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setFittingId(501L);
        fitting.setMemberId(7L);
        fitting.setStatus(status);
        fitting.setResultImageKey("virtual-fittings/7/result.jpg");
        return fitting;
    }

    private static StylingReportRecord report(String status, String requestId) {
        StylingReportRecord report = new StylingReportRecord();
        report.setReportId(71L);
        report.setFittingId(501L);
        report.setRequestId(requestId);
        report.setStatus(status);
        report.setCreatedAt(LocalDateTime.parse("2026-12-16T10:00:00"));
        return report;
    }

    private static void assertCode(VirtualFittingErrorCode expected, Runnable action) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expected.getCode(), exception.getErrorCode().getCode());
    }
}
