package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.client.StylingReportAiClient;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.Data;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.ProductAnalysis;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dto.StylingReportWorkItem;
import com.theFit.domain.virtualfitting.storage.VirtualFittingResultStorage;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StylingReportProcessorTest {
    @Test
    void downloadsCompletedImageAndStoresValidatedAiResult() {
        StylingReportContextService contextService = mock(StylingReportContextService.class);
        VirtualFittingResultStorage storage = mock(VirtualFittingResultStorage.class);
        StylingReportAiClient aiClient = mock(StylingReportAiClient.class);
        StylingReportStateService stateService = mock(StylingReportStateService.class);
        byte[] image = new byte[]{1, 2, 3};
        StylingReportContext context = new StylingReportContext(
                501L, 7L, "virtual-fittings/7/result.jpg",
                new StylingReportAiRequest.BodyProfile(
                        "BODY_RULE_V2", "DETERMINED", "STRAIGHT", List.of("TAG"), "분석"
                ),
                List.of(new StylingReportAiRequest.Product(
                        101L, "셔츠", "SHIRT_BLOUSE", "CASUAL", null, null, null, null, null
                ))
        );
        Data result = new Data(
                "request-1", 501L, "STYLING_REPORT_V1", "PERSONALIZED", "summary",
                List.of(new ProductAnalysis(101L, "reason", List.of(), List.of())),
                List.of(), List.of(), "MODEL_V1"
        );
        when(contextService.load(501L)).thenReturn(context);
        when(storage.download(context.resultImageKey())).thenReturn(image);
        when(aiClient.generate(any(StylingReportAiRequest.class))).thenReturn(result);
        StylingReportWorkItem item = new StylingReportWorkItem(71L, 501L, "request-1");

        new StylingReportProcessor(contextService, storage, aiClient, stateService).process(item);

        var request = org.mockito.ArgumentCaptor.forClass(StylingReportAiRequest.class);
        verify(aiClient).generate(request.capture());
        assertEquals("request-1", request.getValue().requestId());
        assertEquals(101L, request.getValue().products().getFirst().productId());
        verify(stateService).complete(item, result);
    }

    @Test
    void recordsMappedFailureWithoutLeakingExceptionDetails() {
        StylingReportContextService contextService = mock(StylingReportContextService.class);
        VirtualFittingResultStorage storage = mock(VirtualFittingResultStorage.class);
        StylingReportAiClient aiClient = mock(StylingReportAiClient.class);
        StylingReportStateService stateService = mock(StylingReportStateService.class);
        StylingReportContext context = new StylingReportContext(501L, 7L, "result.jpg", null, List.of());
        StylingReportWorkItem item = new StylingReportWorkItem(71L, 501L, "request-1");
        when(contextService.load(501L)).thenReturn(context);
        when(storage.download("result.jpg")).thenReturn(new byte[]{1});
        when(aiClient.generate(any())).thenThrow(new BusinessException(VirtualFittingErrorCode.STYLING_REPORT_TIMEOUT));

        new StylingReportProcessor(contextService, storage, aiClient, stateService).process(item);

        verify(stateService).fail(item, "STYLING_REPORT_TIMEOUT");
    }
}
