package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.VirtualFittingQueueCapacity;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.concurrent.RejectedExecutionException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "app.virtual-fitting.scheduler.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class VirtualFittingDispatcher {
    private final VirtualFittingDao virtualFittingDao;
    private final VirtualFittingStateService stateService;
    private final VirtualFittingProcessor processor;
    private final ThreadPoolTaskExecutor virtualFittingExecutor;
    private final Set<Long> queuedPendingIds = ConcurrentHashMap.newKeySet();

    @Scheduled(fixedDelayString = "${app.virtual-fitting.poll-interval:1000}")
    public void dispatchPending() {
        int availableCapacity = Math.max(
                0,
                virtualFittingExecutor.getMaxPoolSize()
                        - virtualFittingExecutor.getActiveCount()
        ) + virtualFittingExecutor.getThreadPoolExecutor().getQueue().remainingCapacity();
        if (availableCapacity == 0) {
            return;
        }

        int queryLimit = Math.min(
                VirtualFittingQueueCapacity.MAX_ACTIVE_JOBS,
                availableCapacity + queuedPendingIds.size()
        );
        for (Long fittingId : virtualFittingDao.findPendingFittingIds(queryLimit)) {
            if (!queuedPendingIds.add(fittingId)) {
                continue;
            }
            try {
                virtualFittingExecutor.execute(() -> {
                    try {
                        boolean claimed = stateService.claim(fittingId);
                        queuedPendingIds.remove(fittingId);
                        if (claimed) {
                            processor.process(fittingId);
                        }
                    } catch (RuntimeException exception) {
                        queuedPendingIds.remove(fittingId);
                        log.error("가상 피팅 작업 실행 실패. fittingId={}, cause={}",
                                fittingId, exception.getClass().getSimpleName());
                    }
                });
            } catch (RejectedExecutionException exception) {
                queuedPendingIds.remove(fittingId);
                log.debug("가상 피팅 작업 큐가 일시적으로 가득 차 PENDING 상태를 유지합니다. fittingId={}",
                        fittingId);
                break;
            } catch (RuntimeException exception) {
                queuedPendingIds.remove(fittingId);
                log.error("가상 피팅 작업 제출 실패. fittingId={}, cause={}",
                        fittingId, exception.getClass().getSimpleName());
                break;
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
