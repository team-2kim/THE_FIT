package com.theFit.domain.member.model.service;

import com.theFit.domain.member.exception.MemberErrorCode;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.*;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.security.JwtTokenService;
import com.theFit.global.security.AccessTokenStore;
import com.theFit.domain.member.model.dto.EmailAvailabilityRequest;
import com.theFit.domain.member.model.dto.EmailAvailabilityResponse;
import com.theFit.domain.member.model.dto.LoginRequest;
import com.theFit.domain.member.model.dto.LoginResponse;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberServiceImpl implements MemberService {

    private final MemberDao memberDao;
    private final PasswordEncoder passwordEncoder;

    private final JwtTokenService jwtTokenService;
    private final AccessTokenStore accessTokenStore;

    @Override
    @Transactional
    public MemberResponse signup(SignupRequest request) {

        // 1. 이메일 정규화
        String email = request.email();

        // 2. 이메일 중복 확인
        if (memberDao.findByEmail(email) != null) {
            throw new BusinessException(
                    MemberErrorCode.DUPLICATE_EMAIL
            );
        }

        // 3. 회원 객체 생성
        Member member = new Member();

        member.setEmail(email);
        member.setPassword(
                passwordEncoder.encode(request.password())
        );
        member.setNickname(request.nickname());
        member.setName(request.name());
        member.setPhone(request.phone());

        // 4. 회원 정보 저장
        try {
            int result = memberDao.insertMember(member);

            if (result != 1) {
                throw new BusinessException(
                        CommonErrorCode.INTERNAL_SERVER_ERROR
                );
            }

        } catch (DuplicateKeyException e) {

            String message = e.getMostSpecificCause().getMessage();

            if (message != null &&
                    (message.contains("'members.email'") ||
                            message.contains("'email'"))) {

                throw new BusinessException(
                        MemberErrorCode.DUPLICATE_EMAIL
                );
            }

            throw e;
        }

        // 5. 저장된 회원정보 조회
        Member savedMember =
                memberDao.findById(member.getMemberId());

        if (savedMember == null) {
            throw new BusinessException(
                    CommonErrorCode.INTERNAL_SERVER_ERROR
            );
        }

        // 6. 응답 DTO 변환
        return MemberResponse.from(savedMember);
    }

    @Override
    @Transactional(readOnly = true)
    public EmailAvailabilityResponse checkEmailAvailability(
            EmailAvailabilityRequest request
    ) {
        boolean available =
                memberDao.findByEmail(request.email()) == null;

        return new EmailAvailabilityResponse(available);
    }

    @Override
    public LoginResponse login(LoginRequest request) {

        // 1. 이메일로 회원 조회
        Member member = memberDao.findByEmail(
                request.email()
        );

        // 2. 존재하지 않는 회원
        if (member == null) {
            throw new BusinessException(
                    MemberErrorCode.INVALID_CREDENTIALS
            );
        }

        // 3. 비밀번호 검증
        if (!passwordEncoder.matches(
                request.password(),
                member.getPassword()
        )) {
            throw new BusinessException(
                    MemberErrorCode.INVALID_CREDENTIALS
            );
        }

        // 4. 회원 상태 검증
        if (!"ACTIVE".equals(member.getStatus())) {
            throw new BusinessException(
                    MemberErrorCode.INVALID_CREDENTIALS
            );
        }

        // 5. JWT Access Token 발급
        Jwt token = jwtTokenService.issueAccessToken(
                member.getMemberId()
        );

        // 6. Redis에 활성 토큰 등록
        accessTokenStore.save(
                token.getId(),
                member.getMemberId(),
                token.getExpiresAt()
        );

        // 7. 로그인 응답 반환
        return new LoginResponse(
                token.getTokenValue(),
                "Bearer",
                jwtTokenService.getExpiresIn(),
                MemberResponse.from(member)
        );
    }

    @Override
    public void logout(String tokenId) {
        accessTokenStore.delete(tokenId);
    }
}