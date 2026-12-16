package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.model.dao.StylingReportDao;
import com.theFit.domain.virtualfitting.model.dto.StylingReportWorkItem;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StylingReportDispatcherTest {
    @Test
    void queueRejectionKeepsAcceptedReportPending() {
        StylingReportDao dao = mock(StylingReportDao.class);
        StylingReportStateService state = mock(StylingReportStateService.class);
        StylingReportWorkItem item = new StylingReportWorkItem(71L, 501L, "request-1");
        when(dao.findPendingWorkItems(10)).thenReturn(List.of(item));
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor() {
            @Override
            public void execute(Runnable task) {
                throw new RejectedExecutionException("full");
            }
        };
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(8);
        executor.initialize();

        new StylingReportDispatcher(dao, state, mock(StylingReportProcessor.class), executor)
                .dispatchPending();

        verify(state, never()).claim(item);
        verify(state, never()).fail(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString());
        executor.shutdown();
    }

    @Test
    void claimsWithRequestIdOnlyWhenSubmittedWorkerStarts() {
        StylingReportDao dao = mock(StylingReportDao.class);
        StylingReportStateService state = mock(StylingReportStateService.class);
        StylingReportProcessor processor = mock(StylingReportProcessor.class);
        StylingReportWorkItem item = new StylingReportWorkItem(71L, 501L, "request-1");
        when(dao.findPendingWorkItems(10)).thenReturn(List.of(item));
        when(state.claim(item)).thenReturn(true);
        CapturingExecutor executor = new CapturingExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(8);
        executor.initialize();
        StylingReportDispatcher dispatcher = new StylingReportDispatcher(dao, state, processor, executor);

        dispatcher.dispatchPending();
        verify(state, never()).claim(item);
        assertEquals(1, executor.tasks.size());
        executor.tasks.getFirst().run();
        verify(state).claim(item);
        verify(processor).process(item);
        executor.shutdown();
    }

    @Test
    void recoveryUsesTwentyMinuteProcessingThreshold() {
        StylingReportStateService state = mock(StylingReportStateService.class);
        StylingReportDispatcher dispatcher = new StylingReportDispatcher(
                mock(StylingReportDao.class), state, mock(StylingReportProcessor.class),
                mock(ThreadPoolTaskExecutor.class)
        );

        dispatcher.failStale();

        verify(state).failStale(20);
    }

    private static final class CapturingExecutor extends ThreadPoolTaskExecutor {
        private final List<Runnable> tasks = new java.util.ArrayList<>();

        @Override
        public void execute(Runnable task) {
            tasks.add(task);
        }

        @Override
        public void shutdown() {
            super.shutdown();
        }
    }
}
