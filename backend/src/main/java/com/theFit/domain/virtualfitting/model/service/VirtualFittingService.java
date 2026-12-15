package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingRequest;
import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingResponse;

public interface VirtualFittingService {
    CreateVirtualFittingResponse create(Long memberId, CreateVirtualFittingRequest request);

    VirtualFittingResponse get(Long memberId, Long fittingId);
}
