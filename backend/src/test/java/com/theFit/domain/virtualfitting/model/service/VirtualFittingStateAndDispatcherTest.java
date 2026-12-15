package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VirtualFittingStateAndDispatcherTest {

    @Test
    void claimUsesDatabaseCompareAndSetAndRejectsDuplicateClaim() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        when(dao.claimPending(501L)).thenReturn(1, 0);
        VirtualFittingStateService state = new VirtualFittingStateService(dao);

        assertTrue(state.claim(501L));
        assertFalse(state.claim(501L));
        verify(dao, times(2)).claimPending(501L);
    }

    @Test
    void completionAndFailureAreDelegatedToConditionalDatabaseTransitions() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        when(dao.markCompleted(501L, "key.jpg", "VTO_V1")).thenReturn(1);
        when(dao.markCompleted(502L, "key.jpg", "VTO_V1")).thenReturn(0);
        VirtualFittingStateService state = new VirtualFittingStateService(dao);

        assertTrue(state.complete(501L, "key.jpg", "VTO_V1"));
        assertFalse(state.complete(502L, "key.jpg", "VTO_V1"));
        state.fail(501L, "VIRTUAL_FITTING_TIMEOUT");
        verify(dao).markFailed(501L, "VIRTUAL_FITTING_TIMEOUT");
    }

    @Test
    void staleJobsAreFailedWithRestartRecoveryCode() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        when(dao.markStaleFailed(20, "FITTING_PROCESS_INTERRUPTED")).thenReturn(2);
        VirtualFittingStateService state = new VirtualFittingStateService(dao);

        assertEquals(2, state.failStale(20));
        verify(dao).markStaleFailed(20,
                VirtualFittingErrorCode.FITTING_PROCESS_INTERRUPTED.getCode());
    }

    @Test
    void queueRejectionLeavesAcceptedRequestPendingForNextDispatch() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        VirtualFittingStateService state = mock(VirtualFittingStateService.class);
        VirtualFittingProcessor processor = mock(VirtualFittingProcessor.class);
        when(dao.findPendingFittingIds(10)).thenReturn(List.of(501L));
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
        VirtualFittingDispatcher dispatcher = new VirtualFittingDispatcher(
                dao, state, processor, executor
        );

        dispatcher.dispatchPending();

        verify(state, never()).claim(501L);
        verify(state, never()).fail(anyLong(), anyString());
        verifyNoInteractions(processor);
        executor.shutdown();
    }

    @Test
    void dispatcherClaimsOnlyWhenWorkerStartsAndSkipsDuplicateClaim() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        VirtualFittingStateService state = mock(VirtualFittingStateService.class);
        VirtualFittingProcessor processor = mock(VirtualFittingProcessor.class);
        when(dao.findPendingFittingIds(10)).thenReturn(List.of(501L));
        when(state.claim(501L)).thenReturn(false);
        CapturingExecutor executor = new CapturingExecutor();
        VirtualFittingDispatcher dispatcher = new VirtualFittingDispatcher(
                dao, state, processor, executor
        );

        dispatcher.dispatchPending();

        assertEquals(1, executor.tasks.size());
        verifyNoInteractions(state, processor);
        executor.tasks.getFirst().run();
        verify(state).claim(501L);
        verifyNoInteractions(processor);
        verify(state, never()).fail(anyLong(), anyString());
        executor.shutdown();
    }

    @Test
    void dispatcherProcessesRequestAfterWorkerClaimsIt() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        VirtualFittingStateService state = mock(VirtualFittingStateService.class);
        VirtualFittingProcessor processor = mock(VirtualFittingProcessor.class);
        when(dao.findPendingFittingIds(10)).thenReturn(List.of(501L));
        when(state.claim(501L)).thenReturn(true);
        CapturingExecutor executor = new CapturingExecutor();
        VirtualFittingDispatcher dispatcher = new VirtualFittingDispatcher(
                dao, state, processor, executor
        );

        dispatcher.dispatchPending();
        verifyNoInteractions(state, processor);
        executor.tasks.getFirst().run();

        verify(state).claim(501L);
        verify(processor).process(501L);
        executor.shutdown();
    }

    @Test
    void dispatcherLimitsPendingQueryToAvailableExecutorCapacity() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        VirtualFittingStateService state = mock(VirtualFittingStateService.class);
        ThreadPoolTaskExecutor executor = mock(ThreadPoolTaskExecutor.class);
        ThreadPoolExecutor threadPoolExecutor = mock(ThreadPoolExecutor.class);
        BlockingQueue<Runnable> queue = mock(BlockingQueue.class);
        when(executor.getMaxPoolSize()).thenReturn(2);
        when(executor.getActiveCount()).thenReturn(1);
        when(executor.getThreadPoolExecutor()).thenReturn(threadPoolExecutor);
        when(threadPoolExecutor.getQueue()).thenReturn(queue);
        when(queue.remainingCapacity()).thenReturn(3);
        when(dao.findPendingFittingIds(4)).thenReturn(List.of());

        new VirtualFittingDispatcher(
                dao, state, mock(VirtualFittingProcessor.class), executor
        ).dispatchPending();

        verify(dao).findPendingFittingIds(4);
    }

    @Test
    void recoveryRunsWithTwentyMinuteStaleThreshold() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        VirtualFittingStateService state = mock(VirtualFittingStateService.class);
        VirtualFittingDispatcher dispatcher = new VirtualFittingDispatcher(
                dao, state, mock(VirtualFittingProcessor.class), mock(ThreadPoolTaskExecutor.class)
        );

        dispatcher.failStaleJobs();

        verify(state).failStale(20);
    }

    private static final class CapturingExecutor extends ThreadPoolTaskExecutor {
        private final List<Runnable> tasks = new java.util.ArrayList<>();

        private CapturingExecutor() {
            setCorePoolSize(2);
            setMaxPoolSize(2);
            setQueueCapacity(8);
            initialize();
        }

        @Override
        public void execute(Runnable task) {
            tasks.add(task);
        }
    }
}
