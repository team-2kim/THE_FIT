package com.theFit.domain.member.model.dto;

public record MemberResponse(

        Long memberId,
        String email,
        String nickname,
        String name,
        String phone,
        String role,
        String status

) {

    public static MemberResponse from(Member member) {
        return new MemberResponse(
                member.getMemberId(),
                member.getEmail(),
                member.getNickname(),
                member.getName(),
                member.getPhone(),
                member.getRole(),
                member.getStatus()
        );
    }
}