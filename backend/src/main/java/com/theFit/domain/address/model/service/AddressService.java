package com.theFit.domain.address.model.service;

import com.theFit.domain.address.model.dto.AddressCreateRequest;
import com.theFit.domain.address.model.dto.AddressResponse;
import com.theFit.domain.address.model.dto.AddressUpdateRequest;

import java.util.List;

public interface AddressService {

    List<AddressResponse> getAddresses(Long memberId);

    AddressResponse getAddress(Long memberId, Long addressId);

    AddressResponse createAddress(Long memberId, AddressCreateRequest request);

    AddressResponse updateAddress(Long memberId, Long addressId, AddressUpdateRequest request);

    void deleteAddress(Long memberId, Long addressId);

    AddressResponse setDefaultAddress(Long memberId, Long addressId);
}
