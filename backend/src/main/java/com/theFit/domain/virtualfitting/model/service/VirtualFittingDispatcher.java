package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.concurrent.RejectedExecutionException;

@Slf4j
@Component
@RequiredArgsConstructor
public class VirtualFittingDispatcher {
    private final VirtualFittingDao virtualFittingDao;
    private final VirtualFittingStateService stateService;
    private final VirtualFittingProcessor processor;
    private final ThreadPoolTaskExecutor virtualFittingExecutor;

    @Scheduled(fixedDelayString = "${app.virtual-fitting.poll-interval:1000}")
    public void dispatchPending() {
        for (Long fittingId : virtualFittingDao.findPendingFittingIds(8)) {
            try {
                if (!stateService.claim(fittingId)) {
                    continue;
                }
                virtualFittingExecutor.execute(() -> processor.process(fittingId));
            } catch (RejectedExecutionException exception) {
                stateService.fail(
                        fittingId,
                        VirtualFittingErrorCode.FITTING_PROCESSING_UNAVAILABLE.getCode()
                );
                log.warn("가상 피팅 작업 큐가 가득 차 요청을 실패 처리했습니다. fittingId={}", fittingId);
            } catch (RuntimeException exception) {
                log.error("가상 피팅 작업 제출 실패. fittingId={}, cause={}",
                        fittingId, exception.getClass().getSimpleName());
            }
        }
    }

    @Scheduled(fixedDelayString = "${app.virtual-fitting.recovery-interval:60000}")
    public void failStaleJobs() {
        try {
            int failed = stateService.failStale(20);
            if (failed > 0) {
                log.warn("오래된 가상 피팅 작업을 중단 처리했습니다. count={}", failed);
            }
        } catch (RuntimeException exception) {
            log.error("오래된 가상 피팅 작업 복구 실패. cause={}",
                    exception.getClass().getSimpleName());
        }
    }
}
