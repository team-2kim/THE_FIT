package com.theFit.domain.bodyprofile.model.service;

import com.theFit.domain.bodyprofile.client.BodyAnalysisClient;
import com.theFit.domain.bodyprofile.exception.BodyProfileErrorCode;
import com.theFit.domain.bodyprofile.model.dao.BodyProfileDao;
import com.theFit.domain.bodyprofile.model.dto.*;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BodyAnalysisService {

    private final BodyProfileDao bodyProfileDao;
    private final BodyAnalysisClient bodyAnalysisClient;
    private final JsonMapper jsonMapper;

    public BodyProfileResponse analyze(Long memberId) {

        // 1. 저장된 체형 설문 확인
        BodyProfile profile =
                bodyProfileDao.findByMemberId(memberId);

        if (profile == null) {
            throw new BusinessException(
                    CommonErrorCode.NOT_FOUND
            );
        }

        // 2. 분석 요청 UUID 생성
        String requestId = UUID.randomUUID().toString();

        // 3. 분석 진행 상태 등록
        int started = bodyProfileDao.startAnalysis(
                memberId, requestId
        );

        if (started != 1) {
            throw new BusinessException(
                    CommonErrorCode.CONFLICT
            );
        }

        // 4. AI 호출 및 응답 변환
        BodyProfile result = new BodyProfile();

        try {

            // 분석 시작 이후 저장된 설문 재조회
            BodyProfile current =
                    bodyProfileDao.findByMemberId(memberId);

            if (current == null
                    || !requestId.equals(
                    current.getAnalysisRequestId()
            )) {
                throw new BusinessException(
                        CommonErrorCode.CONFLICT
                );
            }

            AiBodyAnalysisRequest request =
                    new AiBodyAnalysisRequest(
                            requestId,
                            current.getSurveyVersion(),
                            jsonMapper.readTree(
                                    current.getSurveyAnswers()
                            )
                    );

            AiBodyAnalysisResponse.Data data =
                    bodyAnalysisClient.analyze(request);

            result.setMemberId(memberId);
            result.setAnalysisRequestId(requestId);
            result.setBodyType(data.bodyType());

            result.setBodyTags(
                    jsonMapper.writeValueAsString(
                            data.bodyTags()
                    )
            );

            result.setTypeScores(
                    jsonMapper.writeValueAsString(
                            data.typeScores()
                    )
            );

            result.setAnalysisText(data.analysisText());
            result.setClassificationVersion(
                    data.classificationVersion()
            );

            result.setHoldReason(data.holdReason());
            result.setExplanationSource(
                    data.explanationSource()
            );
            result.setFallbackReason(data.fallbackReason());

        } catch (RuntimeException e) {

            // 현재 요청에 대해서만 실패 처리
            bodyProfileDao.failAnalysis(
                    memberId, requestId
            );

            throw e;
        }

        // 5. 분석 결과 저장
        int completed;

        try {
            completed =
                    bodyProfileDao.completeAnalysis(result);
        } catch (RuntimeException e) {

            bodyProfileDao.failAnalysis(
                    memberId, requestId
            );

            throw e;
        }

        // 분석 도중 설문이 변경된 경우 결과 폐기
        if (completed != 1) {
            throw new BusinessException(
                    CommonErrorCode.CONFLICT
            );
        }

        // 6. 최종 분석 결과 조회
        BodyProfile saved =
                bodyProfileDao.findByMemberId(memberId);

        if (saved == null
                || !requestId.equals(
                saved.getAnalysisRequestId()
        )) {
            throw new BusinessException(
                    CommonErrorCode.CONFLICT
            );
        }

        return BodyProfileResponse.from(
                saved, jsonMapper
        );
    }
}