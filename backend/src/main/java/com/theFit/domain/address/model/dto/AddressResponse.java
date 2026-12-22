package com.theFit.domain.address.model.dto;

public record AddressResponse(
        Long addressId,
        String addressName,
        String recipientName,
        String recipientPhone,
        String postalCode,
        String address,
        String addressDetail,
        Boolean isDefault
) {

    public static AddressResponse from(Address address) {
        return new AddressResponse(
                address.getAddressId(),
                address.getAddressName(),
                address.getRecipientName(),
                address.getRecipientPhone(),
                address.getPostalCode(),
                address.getAddress(),
                address.getAddressDetail(),
                address.getIsDefault()
        );
    }
}
