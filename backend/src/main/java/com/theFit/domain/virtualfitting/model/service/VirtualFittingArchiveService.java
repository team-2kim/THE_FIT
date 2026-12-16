package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.model.dto.VirtualFittingArchivePageResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingSaveResponse;

public interface VirtualFittingArchiveService {
    VirtualFittingSaveResponse save(Long memberId, Long fittingId);

    VirtualFittingSaveResponse unsave(Long memberId, Long fittingId);

    VirtualFittingArchivePageResponse getSaved(Long memberId, int page, int size);

    void delete(Long memberId, Long fittingId);
}
