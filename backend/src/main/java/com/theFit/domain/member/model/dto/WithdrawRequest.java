package com.theFit.domain.member.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

import java.nio.charset.StandardCharsets;

public record WithdrawRequest(

        @NotBlank
        String password

) {

    @JsonIgnore
    @AssertTrue(message = "비밀번호는 72바이트 이하여야 합니다.")
    public boolean isPasswordLengthValid() {
        return password == null
                || password.getBytes(
                StandardCharsets.UTF_8
        ).length <= 72;
    }

    @Override
    public String toString() {
        return "WithdrawRequest[PROTECTED]";
    }
}