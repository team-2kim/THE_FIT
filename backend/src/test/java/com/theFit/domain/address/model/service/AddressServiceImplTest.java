package com.theFit.domain.address.model.service;

import com.theFit.domain.address.exception.AddressErrorCode;
import com.theFit.domain.address.model.dao.AddressDao;
import com.theFit.domain.address.model.dto.Address;
import com.theFit.domain.address.model.dto.AddressCreateRequest;
import com.theFit.domain.address.model.dto.AddressUpdateRequest;
import com.theFit.domain.member.exception.MemberErrorCode;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AddressServiceImplTest {

    private AddressDao addressDao;
    private MemberDao memberDao;
    private AddressServiceImpl service;

    @BeforeEach
    void setUp() {
        addressDao = mock(AddressDao.class);
        memberDao = mock(MemberDao.class);
        service = new AddressServiceImpl(addressDao, memberDao);
        when(memberDao.lockById(7L)).thenReturn(7L);
    }

    @Test
    @DisplayName("첫 배송지는 false 요청이어도 기본 배송지로 저장하고 전화번호를 정규화")
    void firstAddressIsDefaultAndPhoneIsNormalized() {
        when(addressDao.countByMemberId(7L)).thenReturn(0);
        when(addressDao.insert(any(Address.class))).thenAnswer(invocation -> {
            Address address = invocation.getArgument(0);
            address.setAddressId(21L);
            return 1;
        });
        when(addressDao.findByMemberAndAddressId(7L, 21L)).thenAnswer(invocation ->
                address(21L, 7L, true, "집", "01012345678", "06236", "서울 주소", null)
        );

        var response = service.createAddress(7L, createRequest(false));

        ArgumentCaptor<Address> captor = ArgumentCaptor.forClass(Address.class);
        verify(addressDao).insert(captor.capture());
        assertTrue(captor.getValue().getIsDefault());
        assertEquals("01012345678", captor.getValue().getRecipientPhone());
        assertEquals("06236", captor.getValue().getPostalCode());
        assertTrue(response.isDefault());
        verify(memberDao).lockById(7L);
    }

    @Test
    @DisplayName("새 기본 배송지 등록은 기존 기본 배송지를 교체")
    void newDefaultAddressReplacesExistingOne() {
        when(addressDao.countByMemberId(7L)).thenReturn(1);
        when(addressDao.insert(any(Address.class))).thenAnswer(invocation -> {
            ((Address) invocation.getArgument(0)).setAddressId(22L);
            return 1;
        });
        when(addressDao.findByMemberAndAddressId(7L, 22L))
                .thenReturn(address(22L, 7L, true, "회사", "01012345678", "06236", "회사 주소", null));

        service.createAddress(7L, createRequest(true));

        ArgumentCaptor<Address> captor = ArgumentCaptor.forClass(Address.class);
        verify(addressDao).insert(captor.capture());
        assertTrue(captor.getValue().getIsDefault());
        verify(addressDao).setDefaultForMember(7L, 22L);
    }

    @Test
    @DisplayName("PATCH에서 상세 주소 명시적 null은 제거하고 생략 필드는 유지")
    void updateDistinguishesMissingFromExplicitNullDetail() {
        Address current = address(30L, 7L, true, "집", "01012345678", "06236", "서울 주소", "101호");
        Address updated = address(30L, 7L, true, "집", "01012345678", "06236", "서울 주소", null);
        when(addressDao.findForUpdateByMemberAndAddressId(7L, 30L)).thenReturn(current);
        when(addressDao.findByMemberAndAddressId(7L, 30L)).thenReturn(updated);

        AddressUpdateRequest request = new AddressUpdateRequest();
        request.setAddressDetail(null);
        var response = service.updateAddress(7L, 30L, request);

        ArgumentCaptor<Address> captor = ArgumentCaptor.forClass(Address.class);
        verify(addressDao).updateFields(captor.capture());
        assertEquals("집", captor.getValue().getAddressName());
        assertNull(captor.getValue().getAddressDetail());
        assertNull(response.addressDetail());
    }

    @Test
    @DisplayName("기본 배송지를 일반 배송지로 직접 변경할 수 없음")
    void defaultAddressCannotBeUnsetDirectly() {
        when(addressDao.findForUpdateByMemberAndAddressId(7L, 30L))
                .thenReturn(address(30L, 7L, true, "집", "01012345678", "06236", "서울 주소", null));
        AddressUpdateRequest request = new AddressUpdateRequest();
        request.setIsDefault(false);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.updateAddress(7L, 30L, request));

        assertEquals(AddressErrorCode.DEFAULT_ADDRESS_REQUIRED, exception.getErrorCode());
        verify(addressDao, never()).updateFields(any());
    }

    @Test
    @DisplayName("기본 배송지 삭제 시 가장 최근 남은 주소를 기본으로 지정")
    void deleteDefaultPromotesMostRecentRemainingAddress() {
        when(addressDao.findForUpdateByMemberAndAddressId(7L, 30L))
                .thenReturn(address(30L, 7L, true, "집", "01012345678", "06236", "서울 주소", null));
        when(addressDao.findMostRecentOtherForUpdate(7L, 30L))
                .thenReturn(address(31L, 7L, false, "회사", "01012345678", "06237", "회사 주소", null));
        when(addressDao.deleteByMemberAndAddressId(7L, 30L)).thenReturn(1);

        service.deleteAddress(7L, 30L);

        verify(addressDao).setDefaultForMember(7L, 31L);
    }

    @Test
    @DisplayName("타 회원 배송지는 존재하지 않는 주소와 동일하게 처리")
    void otherMembersAddressIsNotFound() {
        when(addressDao.findByMemberAndAddressId(7L, 99L)).thenReturn(null);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.getAddress(7L, 99L));

        assertEquals(AddressErrorCode.ADDRESS_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    @DisplayName("회원 행 잠금 대상이 없으면 수정 작업을 수행하지 않음")
    void missingMemberCannotMutateAddresses() {
        when(memberDao.lockById(8L)).thenReturn(null);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.createAddress(8L, createRequest(false)));

        assertEquals(MemberErrorCode.MEMBER_NOT_FOUND, exception.getErrorCode());
        verifyNoInteractions(addressDao);
    }

    @Test
    @DisplayName("연락처와 우편번호를 직접 서비스 호출에서도 검증")
    void invalidPhoneAndPostalCodeAreRejected() {
        when(addressDao.countByMemberId(7L)).thenReturn(0);
        AddressCreateRequest badPhone = new AddressCreateRequest(
                "집", "홍길동", "not-a-phone", "06236", "서울 주소", null, false
        );
        BusinessException phoneException = assertThrows(BusinessException.class,
                () -> service.createAddress(7L, badPhone));
        assertEquals(CommonErrorCode.INVALID_INPUT, phoneException.getErrorCode());

        AddressCreateRequest badPostalCode = new AddressCreateRequest(
                "집", "홍길동", "010-1234-5678", "6236", "서울 주소", null, false
        );
        BusinessException postalException = assertThrows(BusinessException.class,
                () -> service.createAddress(7L, badPostalCode));
        assertEquals(CommonErrorCode.INVALID_INPUT, postalException.getErrorCode());
        verify(addressDao, never()).insert(any());
    }

    private static AddressCreateRequest createRequest(Boolean isDefault) {
        return new AddressCreateRequest(
                " 집 ", " 홍길동 ", "010-1234-5678", "06236", " 서울 주소 ", " 101호 ", isDefault
        );
    }

    private static Address address(
            Long id,
            Long memberId,
            boolean isDefault,
            String name,
            String phone,
            String postalCode,
            String value,
            String detail
    ) {
        Address address = new Address();
        address.setAddressId(id);
        address.setMemberId(memberId);
        address.setAddressName(name);
        address.setRecipientName("홍길동");
        address.setRecipientPhone(phone);
        address.setPostalCode(postalCode);
        address.setAddress(value);
        address.setAddressDetail(detail);
        address.setIsDefault(isDefault);
        return address;
    }
}
