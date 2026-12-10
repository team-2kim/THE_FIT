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

    MemberResponse getMyInfo(Long memberId);

    MemberResponse updateMyInfo(
            Long memberId,
            MemberUpdateRequest request
    );

    void changePassword(
            Long memberId,
            PasswordChangeRequest request,
            String tokenId
    );

    void withdraw(
            Long memberId,
            WithdrawRequest request,
            String tokenId
    );
}