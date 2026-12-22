package com.theFit.domain.address.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Address {

    private Long addressId;
    private Long memberId;
    private String addressName;
    private String recipientName;
    private String recipientPhone;
    private String postalCode;
    private String address;
    private String addressDetail;
    private Boolean isDefault;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
