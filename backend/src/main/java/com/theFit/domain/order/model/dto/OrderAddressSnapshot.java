package com.theFit.domain.order.model.dto;

import lombok.Data;

@Data
public class OrderAddressSnapshot {

    private Long addressId;
    private String addressName;
    private String recipientName;
    private String recipientPhone;
    private String postalCode;
    private String address;
    private String addressDetail;
    private Boolean isDefault;
}
