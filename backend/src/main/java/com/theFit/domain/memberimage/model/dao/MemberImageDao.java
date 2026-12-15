package com.theFit.domain.memberimage.model.dao;

import com.theFit.domain.memberimage.model.dto.MemberImage;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberImageDao {

    // 회원 행 잠금
    Long lockActiveMember(
            @Param("memberId") Long memberId
    );

    // 활성 전신사진 조회
    MemberImage findActiveImage(
            @Param("memberId") Long memberId
    );

    MemberImage findActiveImageById(
            @Param("memberId") Long memberId,
            @Param("imageId") Long imageId
    );

    // 전신사진 등록
    int insertImage(MemberImage image);

    // 전신사진 비활성화 및 삭제 처리
    int deactivateImage(
            @Param("memberId") Long memberId,
            @Param("imageId") Long imageId
    );
}
