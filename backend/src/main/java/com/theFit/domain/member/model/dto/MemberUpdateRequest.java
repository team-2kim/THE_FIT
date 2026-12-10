package com.theFit.domain.member.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;

public record MemberUpdateRequest(

        @Size(max = 20)
        String nickname,

        @Size(max = 50)
        String name,

        @Size(max = 20)
        String phone

) {

    @JsonIgnore
    @AssertTrue(message = "닉네임은 공백일 수 없습니다.")
    public boolean isNicknameValid() {
        return nickname == null || !nickname.isBlank();
    }

    @JsonIgnore
    @AssertTrue(message = "수정할 회원정보를 입력해주세요.")
    public boolean isUpdateValid() {
        return nickname != null
                || name != null
                || phone != null;
    }
}