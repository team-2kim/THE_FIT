package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.model.VirtualFittingQueueCapacity;
import com.theFit.domain.virtualfitting.model.dao.StylingReportDao;
import com.theFit.domain.virtualfitting.model.dto.StylingReportWorkItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.virtual-fitting.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class StylingReportDispatcher {
    private final StylingReportDao stylingReportDao;
    private final StylingReportStateService stateService;
    private final StylingReportProcessor processor;
    private final ThreadPoolTaskExecutor virtualFittingExecutor;
    private final Set<String> queuedRequests = ConcurrentHashMap.newKeySet();

    @Scheduled(fixedDelayString = "${app.styling-report.poll-interval:1000}")
    public void dispatchPending() {
        int available = Math.max(0, virtualFittingExecutor.getMaxPoolSize()
                - virtualFittingExecutor.getActiveCount())
                + virtualFittingExecutor.getThreadPoolExecutor().getQueue().remainingCapacity();
        if (available == 0) return;
        int limit = Math.min(VirtualFittingQueueCapacity.MAX_ACTIVE_JOBS, available + queuedRequests.size());
        for (StylingReportWorkItem item : stylingReportDao.findPendingWorkItems(limit)) {
            if (!queuedRequests.add(item.requestId())) continue;
            try {
                virtualFittingExecutor.execute(() -> {
                    try {
                        if (stateService.claim(item)) processor.process(item);
                    } catch (RuntimeException exception) {
                        log.error("스타일링 리포트 작업 실행 실패. fittingId={}, cause={}",
                                item.fittingId(), exception.getClass().getSimpleName());
                    } finally {
                        queuedRequests.remove(item.requestId());
                    }
                });
            } catch (RejectedExecutionException exception) {
                queuedRequests.remove(item.requestId());
                log.debug("스타일링 리포트 대기열 포화로 PENDING 상태를 유지합니다. fittingId={}", item.fittingId());
                break;
            } catch (RuntimeException exception) {
                queuedRequests.remove(item.requestId());
                log.error("스타일링 리포트 작업 제출 실패. fittingId={}, cause={}",
                        item.fittingId(), exception.getClass().getSimpleName());
                break;
            }
        }
    }

    @Scheduled(fixedDelayString = "${app.styling-report.recovery-interval:60000}")
    public void failStale() {
        try {
            int failed = stateService.failStale(20);
            if (failed > 0) log.warn("오래된 스타일링 리포트 작업을 실패 처리했습니다. count={}", failed);
        } catch (RuntimeException exception) {
            log.error("오래된 스타일링 리포트 작업 복구 실패. cause={}", exception.getClass().getSimpleName());
        }
    }
}
