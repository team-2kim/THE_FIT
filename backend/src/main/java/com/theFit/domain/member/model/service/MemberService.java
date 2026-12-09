package com.theFit.domain.member.model.service;

import com.theFit.domain.member.model.dto.*;
import jakarta.validation.Valid;

public interface MemberService {

    MemberResponse signup(SignupRequest request);

    EmailAvailabilityResponse checkEmailAvailability(
            EmailAvailabilityRequest request
    );

    LoginResponse login(LoginRequest request);

    void logout(String tokenId);
}