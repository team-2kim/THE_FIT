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

    Long lockById(@Param("memberId") Long memberId);

    // 회원정보 수정
    int updateMember(Member member);

    // 비밀번호 변경
    int updatePassword(
            @Param("memberId") Long memberId,
            @Param("oldPassword") String oldPassword,
            @Param("password") String password
    );

    // 회원 탈퇴
    int withdrawMember(
            @Param("memberId") Long memberId,
            @Param("oldPassword") String oldPassword
    );
}
