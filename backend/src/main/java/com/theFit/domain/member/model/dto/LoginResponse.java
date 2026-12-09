package com.theFit.domain.member.model.dto;

public record LoginResponse(

        String accessToken,
        String tokenType,
        long expiresIn,
        MemberResponse member

) {

    @Override
    public String toString() {
        return "LoginResponse[accessToken=****"
                + ", tokenType=" + tokenType
                + ", expiresIn=" + expiresIn
                + "]";
    }
}