package com.theFit.domain.bodyprofile.model.dao;

import com.theFit.domain.bodyprofile.model.dto.BodyProfile;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface BodyProfileDao {

    // 회원별 체형 프로필 조회
    BodyProfile findByMemberId(
            @Param("memberId") Long memberId
    );

    // 최초 저장 또는 기존 설문 수정
    int upsertBodyProfile(BodyProfile profile);

    // 분석 시작
    int startAnalysis(
            @Param("memberId") Long memberId,
            @Param("requestId") String requestId
    );

    // 분석 완료
    int completeAnalysis(BodyProfile profile);

    // 분석 실패
    int failAnalysis(
            @Param("memberId") Long memberId,
            @Param("requestId") String requestId
    );
    int updateSelectedFittingType(
            @Param("memberId") Long memberId,
            @Param("requestId") String requestId,
            @Param("selectedFittingType") String selectedFittingType
    );
}