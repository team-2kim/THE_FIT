package com.theFit.domain.member.model.service;

import com.theFit.domain.member.model.dto.EmailAvailabilityRequest;
import com.theFit.domain.member.model.dto.EmailAvailabilityResponse;
import com.theFit.domain.member.model.dto.MemberResponse;
import com.theFit.domain.member.model.dto.SignupRequest;

public interface MemberService {

    MemberResponse signup(SignupRequest request);

    EmailAvailabilityResponse checkEmailAvailability(
            EmailAvailabilityRequest request
    );
}