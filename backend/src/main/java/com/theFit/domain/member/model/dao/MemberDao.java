package com.theFit.domain.member.model.dao;

import com.theFit.domain.member.model.dto.Member;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberDao {

    // 회원 등록
    int insertMember(Member member);

    // 이메일로 회원 조회
    Member findByEmail(@Param("email") String email);

    // 회원 ID로 회원 조회
    Member findById(@Param("memberId") Long memberId);
}