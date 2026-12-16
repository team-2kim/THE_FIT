package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.VirtualFittingQueueCapacity;
import com.theFit.domain.virtualfitting.model.dao.StylingReportDao;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.StylingReportCreateResponse;
import com.theFit.domain.virtualfitting.model.dto.StylingReportRecord;
import com.theFit.domain.virtualfitting.model.dto.StylingReportResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StylingReportServiceImpl implements StylingReportService {
    private final VirtualFittingDao virtualFittingDao;
    private final StylingReportDao stylingReportDao;
    private final StylingReportContextService contextService;
    private final JsonMapper jsonMapper;

    @Override
    @Transactional
    public StylingReportCreateResponse create(Long memberId, Long fittingId) {
        VirtualFittingRecord fitting = virtualFittingDao.findByMemberAndIdForUpdate(memberId, fittingId);
        if (fitting == null) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND);
        }
        if (!"COMPLETED".equals(fitting.getStatus())) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_COMPLETED);
        }

        StylingReportRecord existing = stylingReportDao.findByFittingIdForUpdate(fittingId);
        if (existing != null && !"FAILED".equals(existing.getStatus())) {
            return toCreateResponse(existing);
        }
        contextService.load(fittingId);
        if (virtualFittingDao.lockAdmissionGate() == null) {
            throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }
        if (virtualFittingDao.countActiveFittings() >= VirtualFittingQueueCapacity.MAX_ACTIVE_JOBS) {
            throw new BusinessException(VirtualFittingErrorCode.STYLING_REPORT_QUEUE_FULL);
        }

        String requestId = UUID.randomUUID().toString();
        if (existing == null) {
            StylingReportRecord report = new StylingReportRecord();
            report.setFittingId(fittingId);
            report.setRequestId(requestId);
            report.setStatus("PENDING");
            if (stylingReportDao.insert(report) != 1) {
                throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
            }
            existing = stylingReportDao.findByFittingId(fittingId);
        } else {
            if (stylingReportDao.retryFailed(existing.getReportId(), requestId) != 1) {
                throw new BusinessException(CommonErrorCode.CONFLICT);
            }
            existing = stylingReportDao.findByFittingId(fittingId);
        }
        if (existing == null) throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        return toCreateResponse(existing);
    }

    @Override
    @Transactional(readOnly = true)
    public StylingReportResponse get(Long memberId, Long fittingId) {
        if (virtualFittingDao.findByMemberAndId(memberId, fittingId) == null) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND);
        }
        StylingReportRecord record = stylingReportDao.findByFittingId(fittingId);
        if (record == null) {
            throw new BusinessException(VirtualFittingErrorCode.STYLING_REPORT_NOT_FOUND);
        }
        return StylingReportResponse.from(record, jsonMapper);
    }

    private StylingReportCreateResponse toCreateResponse(StylingReportRecord record) {
        return new StylingReportCreateResponse(
                record.getFittingId(), record.getStatus(), record.getRequestId(), record.getCreatedAt()
        );
    }
}
