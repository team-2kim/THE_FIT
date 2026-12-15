package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.concurrent.RejectedExecutionException;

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
    void queueRejectionMovesAcceptedRequestToFailed() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        VirtualFittingStateService state = mock(VirtualFittingStateService.class);
        VirtualFittingProcessor processor = mock(VirtualFittingProcessor.class);
        when(dao.findPendingFittingIds(8)).thenReturn(List.of(501L));
        when(state.claim(501L)).thenReturn(true);
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor() {
            @Override
            public void execute(Runnable task) {
                throw new RejectedExecutionException("full");
            }
        };
        VirtualFittingDispatcher dispatcher = new VirtualFittingDispatcher(
                dao, state, processor, executor
        );

        dispatcher.dispatchPending();

        verify(state).fail(501L,
                VirtualFittingErrorCode.FITTING_PROCESSING_UNAVAILABLE.getCode());
        verifyNoInteractions(processor);
    }

    @Test
    void dispatcherDoesNotSubmitAnAlreadyClaimedTask() {
        VirtualFittingDao dao = mock(VirtualFittingDao.class);
        VirtualFittingStateService state = mock(VirtualFittingStateService.class);
        VirtualFittingProcessor processor = mock(VirtualFittingProcessor.class);
        when(dao.findPendingFittingIds(8)).thenReturn(List.of(501L));
        when(state.claim(501L)).thenReturn(false);
        ThreadPoolTaskExecutor executor = mock(ThreadPoolTaskExecutor.class);
        VirtualFittingDispatcher dispatcher = new VirtualFittingDispatcher(
                dao, state, processor, executor
        );

        dispatcher.dispatchPending();

        verifyNoInteractions(executor, processor);
        verify(state, never()).fail(anyLong(), anyString());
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
}
