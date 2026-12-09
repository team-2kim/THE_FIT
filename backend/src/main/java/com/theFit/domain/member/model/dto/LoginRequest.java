package com.theFit.domain.member.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

public record LoginRequest(

        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotBlank
        @Size(min = 8)
        String password

) {

    public LoginRequest {
        if (email != null) {
            email = email.trim()
                    .toLowerCase(Locale.ROOT);
        }
    }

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
        return "LoginRequest[email=" + email
                + ", password=****]";
    }
}