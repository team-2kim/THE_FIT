package com.theFit.domain.bodyprofile.model.service;

import com.theFit.domain.bodyprofile.model.dao.BodyProfileDao;
import com.theFit.domain.bodyprofile.model.dto.*;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class BodyProfileServiceImpl implements BodyProfileService {

    private final BodyProfileDao bodyProfileDao;
    private final JsonMapper jsonMapper;

    @Override
    @Transactional(readOnly = true)
    public BodyProfileResponse getBodyProfile(Long memberId) {

        BodyProfile profile =
                bodyProfileDao.findByMemberId(memberId);

        if (profile == null) {
            throw new BusinessException(
                    CommonErrorCode.NOT_FOUND
            );
        }

        return BodyProfileResponse.from(
                profile, jsonMapper
        );
    }

    @Override
    @Transactional
    public BodyProfileResponse saveBodyProfile(
            Long memberId,
            BodyProfileRequest request
    ) {

        // 1. 설문 응답 JSON 변환
        String surveyAnswers =
                jsonMapper.writeValueAsString(
                        request.surveyAnswers()
                );

        // 2. 체형 프로필 객체 생성
        BodyProfile profile = new BodyProfile();

        profile.setMemberId(memberId);
        profile.setSurveyVersion(request.surveyVersion());
        profile.setSurveyAnswers(surveyAnswers);

        // 3. 최초 저장 또는 기존 설문 수정
        bodyProfileDao.upsertBodyProfile(profile);

        // 4. 저장된 체형 프로필 재조회
        BodyProfile savedProfile =
                bodyProfileDao.findByMemberId(memberId);

        if (savedProfile == null) {
            throw new BusinessException(
                    CommonErrorCode.INTERNAL_SERVER_ERROR
            );
        }

        // 5. 응답 DTO 변환
        return BodyProfileResponse.from(
                savedProfile, jsonMapper
        );
    }

    // 사용자가 선택한 체형을 검증하고 저장하는 서비스 로직
    @Override
    @Transactional
    public BodyProfileResponse selectFittingType(
            Long memberId,
            String selectedFittingType
    ) {
        BodyProfile profile =
                bodyProfileDao.findByMemberId(memberId);

        if (profile == null) {
            throw new BusinessException(CommonErrorCode.NOT_FOUND);
        }
        if (!"COMPLETED".equals(profile.getAnalysisStatus())
                || !Integer.valueOf(2).equals(profile.getSurveyVersion())
                || profile.getHoldReason() == null) {
            throw new BusinessException(CommonErrorCode.CONFLICT);
        }
        BodyProfileResponse response =
                BodyProfileResponse.from(profile, jsonMapper);
        if (response.recommendedBodyType() == null) {
            if (response.candidateBodyTypes() == null
                    || !response.candidateBodyTypes().valueStream()
                    .anyMatch(candidate ->
                            selectedFittingType.equals(candidate.asText())
                    )) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
        }

        int updated = bodyProfileDao.updateSelectedFittingType(
                memberId,
                profile.getAnalysisRequestId(),
                selectedFittingType
        );
        if (updated != 1) {
            throw new BusinessException(CommonErrorCode.CONFLICT);
        }

        return BodyProfileResponse.from(
                bodyProfileDao.findByMemberId(memberId), jsonMapper
        );
    }
}