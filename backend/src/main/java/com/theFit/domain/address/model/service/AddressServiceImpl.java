package com.theFit.domain.address.model.service;

import com.theFit.domain.address.exception.AddressErrorCode;
import com.theFit.domain.address.model.dao.AddressDao;
import com.theFit.domain.address.model.dto.Address;
import com.theFit.domain.address.model.dto.AddressCreateRequest;
import com.theFit.domain.address.model.dto.AddressResponse;
import com.theFit.domain.address.model.dto.AddressUpdateRequest;
import com.theFit.domain.member.exception.MemberErrorCode;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AddressServiceImpl implements AddressService {

    private static final Pattern POSTAL_CODE = Pattern.compile(AddressCreateRequest.POSTAL_CODE_REGEX);
    private static final Pattern PHONE = Pattern.compile(AddressCreateRequest.PHONE_REGEX);

    private final AddressDao addressDao;
    private final MemberDao memberDao;

    @Override
    @Transactional(readOnly = true)
    public List<AddressResponse> getAddresses(Long memberId) {
        requirePositiveMemberId(memberId);
        return addressDao.findAllByMemberId(memberId).stream()
                .map(AddressResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AddressResponse getAddress(Long memberId, Long addressId) {
        requirePositiveMemberId(memberId);
        return AddressResponse.from(requireAddress(memberId, requirePositiveAddressId(addressId)));
    }

    @Override
    @Transactional
    public AddressResponse createAddress(Long memberId, AddressCreateRequest request) {
        lockMember(memberId);
        if (request == null) throw invalidInput();

        int existingCount = addressDao.countByMemberId(memberId);
        Address address = new Address();
        address.setMemberId(memberId);
        address.setAddressName(requiredText(request.addressName(), 50));
        address.setRecipientName(requiredText(request.recipientName(), 50));
        address.setRecipientPhone(normalizePhone(request.recipientPhone()));
        address.setPostalCode(normalizePostalCode(request.postalCode()));
        address.setAddress(requiredText(request.address(), 255));
        address.setAddressDetail(optionalText(request.addressDetail(), 255));
        address.setIsDefault(existingCount == 0 || Boolean.TRUE.equals(request.isDefault()));

        if (addressDao.insert(address) != 1) throw invalidInput();
        if (Boolean.TRUE.equals(address.getIsDefault())) {
            addressDao.setDefaultForMember(memberId, address.getAddressId());
        }
        return AddressResponse.from(requireAddress(memberId, address.getAddressId()));
    }

    @Override
    @Transactional
    public AddressResponse updateAddress(
            Long memberId,
            Long addressId,
            AddressUpdateRequest request
    ) {
        lockMember(memberId);
        requirePositiveAddressId(addressId);
        if (request == null) throw invalidInput();
        Address current = requireAddressForUpdate(memberId, addressId);

        Address updated = new Address();
        updated.setMemberId(memberId);
        updated.setAddressId(addressId);
        updated.setAddressName(request.isAddressNameProvided()
                ? requiredText(request.getAddressName(), 50) : current.getAddressName());
        updated.setRecipientName(request.isRecipientNameProvided()
                ? requiredText(request.getRecipientName(), 50) : current.getRecipientName());
        updated.setRecipientPhone(request.isRecipientPhoneProvided()
                ? normalizePhone(request.getRecipientPhone()) : current.getRecipientPhone());
        updated.setPostalCode(request.isPostalCodeProvided()
                ? normalizePostalCode(request.getPostalCode()) : current.getPostalCode());
        updated.setAddress(request.isAddressProvided()
                ? requiredText(request.getAddress(), 255) : current.getAddress());
        updated.setAddressDetail(request.isAddressDetailProvided()
                ? optionalText(request.getAddressDetail(), 255) : current.getAddressDetail());

        if (request.isDefaultProvided()) {
            if (request.getIsDefault() == null) throw invalidInput();
            if (Boolean.FALSE.equals(request.getIsDefault()) && Boolean.TRUE.equals(current.getIsDefault())) {
                throw new BusinessException(AddressErrorCode.DEFAULT_ADDRESS_REQUIRED);
            }
        }

        // A PATCH that repeats the current values may report zero changed rows; ownership
        // was already checked and locked above, so this remains a successful no-op.
        addressDao.updateFields(updated);
        if (Boolean.TRUE.equals(request.getIsDefault())) {
            addressDao.setDefaultForMember(memberId, addressId);
        }
        return AddressResponse.from(requireAddress(memberId, addressId));
    }

    @Override
    @Transactional
    public void deleteAddress(Long memberId, Long addressId) {
        lockMember(memberId);
        requirePositiveAddressId(addressId);
        Address current = requireAddressForUpdate(memberId, addressId);
        Address replacement = Boolean.TRUE.equals(current.getIsDefault())
                ? addressDao.findMostRecentOtherForUpdate(memberId, addressId)
                : null;

        if (addressDao.deleteByMemberAndAddressId(memberId, addressId) != 1) {
            throw new BusinessException(AddressErrorCode.ADDRESS_NOT_FOUND);
        }
        if (replacement != null) {
            addressDao.setDefaultForMember(memberId, replacement.getAddressId());
        }
    }

    @Override
    @Transactional
    public AddressResponse setDefaultAddress(Long memberId, Long addressId) {
        lockMember(memberId);
        requirePositiveAddressId(addressId);
        requireAddressForUpdate(memberId, addressId);
        addressDao.setDefaultForMember(memberId, addressId);
        return AddressResponse.from(requireAddress(memberId, addressId));
    }

    private void lockMember(Long memberId) {
        requirePositiveMemberId(memberId);
        if (memberDao.lockById(memberId) == null) {
            throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
    }

    private Address requireAddress(Long memberId, Long addressId) {
        Address address = addressDao.findByMemberAndAddressId(memberId, addressId);
        if (address == null) throw new BusinessException(AddressErrorCode.ADDRESS_NOT_FOUND);
        return address;
    }

    private Address requireAddressForUpdate(Long memberId, Long addressId) {
        Address address = addressDao.findForUpdateByMemberAndAddressId(memberId, addressId);
        if (address == null) throw new BusinessException(AddressErrorCode.ADDRESS_NOT_FOUND);
        return address;
    }

    private String requiredText(String value, int maxLength) {
        if (value == null) throw invalidInput();
        String normalized = value.trim();
        if (normalized.isEmpty() || normalized.length() > maxLength) throw invalidInput();
        return normalized;
    }

    private String optionalText(String value, int maxLength) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        if (normalized.length() > maxLength) throw invalidInput();
        return normalized;
    }

    private String normalizePhone(String value) {
        String trimmed = requiredText(value, 20);
        if (!PHONE.matcher(trimmed).matches()) throw invalidInput();
        return trimmed.replaceAll("[\\s-]", "");
    }

    private String normalizePostalCode(String value) {
        String normalized = requiredText(value, 10);
        if (!POSTAL_CODE.matcher(normalized).matches()) throw invalidInput();
        return normalized;
    }

    private Long requirePositiveAddressId(Long addressId) {
        if (addressId == null || addressId <= 0) throw invalidInput();
        return addressId;
    }

    private void requirePositiveMemberId(Long memberId) {
        if (memberId == null || memberId <= 0) throw invalidInput();
    }

    private BusinessException invalidInput() {
        return new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
