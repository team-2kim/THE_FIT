package com.theFit.domain.member.model.service;

import com.theFit.domain.member.model.dto.MemberResponse;
import com.theFit.domain.member.model.dto.SignupRequest;
import jakarta.validation.Valid;

public interface MemberService {
    MemberResponse signup(SignupRequest request);
}
