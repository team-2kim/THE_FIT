package com.theFit.domain.address.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressCreateRequest(
        @NotBlank(message = "배송지명을 입력해주세요.")
        @Size(max = 50, message = "배송지명은 50자 이하여야 합니다.")
        String addressName,

        @NotBlank(message = "수령인 이름을 입력해주세요.")
        @Size(max = 50, message = "수령인 이름은 50자 이하여야 합니다.")
        String recipientName,

        @NotBlank(message = "연락처를 입력해주세요.")
        @Size(max = 20, message = "연락처는 20자 이하여야 합니다.")
        @Pattern(regexp = PHONE_REGEX, message = "올바른 국내 전화번호를 입력해주세요.")
        String recipientPhone,

        @NotBlank(message = "우편번호를 입력해주세요.")
        @Pattern(regexp = POSTAL_CODE_REGEX, message = "우편번호는 숫자 5자리여야 합니다.")
        String postalCode,

        @NotBlank(message = "주소를 입력해주세요.")
        @Size(max = 255, message = "주소는 255자 이하여야 합니다.")
        String address,

        @Size(max = 255, message = "상세 주소는 255자 이하여야 합니다.")
        String addressDetail,

        Boolean isDefault
) {

    public static final String POSTAL_CODE_REGEX = "\\s*\\d{5}\\s*";
    public static final String PHONE_REGEX =
            "\\s*(?:02|0[3-6][1-5]|070|080|050[2-8]|01[016789])[- ]?\\d{3,4}[- ]?\\d{4}\\s*";
}
