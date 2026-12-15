package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VirtualFittingStateService {
    private final VirtualFittingDao virtualFittingDao;

    @Transactional
    public boolean claim(Long fittingId) {
        return virtualFittingDao.claimPending(fittingId) == 1;
    }

    @Transactional
    public boolean complete(Long fittingId, String resultImageKey, String modelVersion) {
        return virtualFittingDao.markCompleted(fittingId, resultImageKey, modelVersion) == 1;
    }

    @Transactional
    public void fail(Long fittingId, String errorCode) {
        virtualFittingDao.markFailed(fittingId, errorCode);
    }

    @Transactional
    public int failStale(int staleMinutes) {
        return virtualFittingDao.markStaleFailed(
                staleMinutes,
                VirtualFittingErrorCode.FITTING_PROCESS_INTERRUPTED.getCode()
        );
    }
}
