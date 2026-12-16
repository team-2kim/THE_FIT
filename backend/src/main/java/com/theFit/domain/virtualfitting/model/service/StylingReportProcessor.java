package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.client.StylingReportAiClient;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.Data;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dto.StylingReportWorkItem;
import com.theFit.domain.virtualfitting.storage.VirtualFittingResultStorage;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StylingReportProcessor {
    private final StylingReportContextService contextService;
    private final VirtualFittingResultStorage resultStorage;
    private final StylingReportAiClient aiClient;
    private final StylingReportStateService stateService;

    public void process(StylingReportWorkItem item) {
        try {
            StylingReportContext context = contextService.load(item.fittingId());
            byte[] image = resultStorage.download(context.resultImageKey());
            Data result = aiClient.generate(new StylingReportAiRequest(
                    item.requestId(),
                    item.fittingId(),
                    context.bodyProfile(),
                    context.products(),
                    image
            ));
            stateService.complete(item, result);
        } catch (BusinessException exception) {
            ErrorCode errorCode = exception.getErrorCode();
            stateService.fail(item, errorCode.getCode());
            log.warn("스타일링 리포트 작업 실패. fittingId={}, errorCode={}",
                    item.fittingId(), errorCode.getCode());
        } catch (RuntimeException exception) {
            stateService.fail(item, VirtualFittingErrorCode.STYLING_REPORT_FAILED.getCode());
            log.error("스타일링 리포트 작업 중 내부 오류. fittingId={}, cause={}",
                    item.fittingId(), exception.getClass().getSimpleName());
        }
    }
}
