package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.Data;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.StylingReportDao;
import com.theFit.domain.virtualfitting.model.dto.StylingReportRecord;
import com.theFit.domain.virtualfitting.model.dto.StylingReportWorkItem;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class StylingReportStateService {
    private final StylingReportDao stylingReportDao;
    private final JsonMapper jsonMapper;

    @Transactional
    public boolean claim(StylingReportWorkItem item) {
        return stylingReportDao.claimPending(item.reportId(), item.requestId()) == 1;
    }

    @Transactional
    public boolean complete(StylingReportWorkItem item, Data data) {
        StylingReportRecord record = new StylingReportRecord();
        record.setReportId(item.reportId());
        record.setRequestId(item.requestId());
        record.setAnalysisType(data.analysisType());
        record.setSummary(data.summary());
        try {
            record.setProductAnalyses(jsonMapper.writeValueAsString(data.productAnalyses()));
            record.setStylingTips(jsonMapper.writeValueAsString(data.stylingTips()));
            record.setAlternativeSuggestions(jsonMapper.writeValueAsString(data.alternativeSuggestions()));
        } catch (RuntimeException exception) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_GENERATED_REPORT);
        }
        record.setReportVersion(data.reportVersion());
        record.setModelVersion(data.modelVersion());
        return stylingReportDao.complete(record) == 1;
    }

    @Transactional
    public void fail(StylingReportWorkItem item, String errorCode) {
        stylingReportDao.fail(item.reportId(), item.requestId(), errorCode);
    }

    @Transactional
    public int failStale(int staleMinutes) {
        return stylingReportDao.failStale(
                staleMinutes,
                VirtualFittingErrorCode.STYLING_REPORT_FAILED.getCode()
        );
    }
}
