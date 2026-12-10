package com.theFit.domain.member.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.nio.charset.StandardCharsets;

public record PasswordChangeRequest(

        @NotBlank
        String currentPassword,

        @NotBlank
        @Size(min = 8)
        String newPassword

) {

    @JsonIgnore
    @AssertTrue(message = "비밀번호는 72바이트 이하여야 합니다.")
    public boolean isPasswordLengthValid() {

        return isValid(currentPassword)
                && isValid(newPassword);
    }

    private boolean isValid(String password) {
        return password == null
                || password.getBytes(
                StandardCharsets.UTF_8
        ).length <= 72;
    }

    @Override
    public String toString() {
        return "PasswordChangeRequest[PROTECTED]";
    }
}