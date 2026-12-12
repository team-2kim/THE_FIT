package com.theFit.domain.bodyprofile.model.service;

import com.theFit.domain.bodyprofile.model.dto.BodyProfileRequest;
import com.theFit.domain.bodyprofile.model.dto.BodyProfileResponse;

public interface BodyProfileService {

    BodyProfileResponse getBodyProfile(Long memberId);

    BodyProfileResponse saveBodyProfile(
            Long memberId,
            BodyProfileRequest request
    );
    BodyProfileResponse selectFittingType(
            Long memberId,
            String selectedFittingType
    );
}