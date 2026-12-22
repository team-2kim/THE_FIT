package com.theFit.domain.address.model.dao;

import com.theFit.domain.address.exception.AddressErrorCode;
import com.theFit.domain.address.model.dto.AddressCreateRequest;
import com.theFit.domain.address.model.dto.AddressUpdateRequest;
import com.theFit.domain.address.model.service.AddressService;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AddressDaoIntegrationTest {

    @Autowired
    private AddressService addressService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("주소 CRUD와 기본 배송지 우선, 최신 등록 순 정렬을 MySQL에서 검증")
    void crudAndMemberOrdering() {
        Long memberId = createMember();
        var first = addressService.createAddress(memberId, request("집", false, "01234"));
        var second = addressService.createAddress(memberId, request("회사", false, "06236"));
        var third = addressService.createAddress(memberId, request("학교", false, "06236"));

        assertTrue(first.isDefault());
        assertFalse(second.isDefault());
        assertFalse(third.isDefault());
        assertEquals("01234", first.postalCode());
        assertEquals(List.of(first.addressId(), third.addressId(), second.addressId()),
                addressService.getAddresses(memberId).stream().map(item -> item.addressId()).toList());

        var changed = addressService.setDefaultAddress(memberId, second.addressId());
        assertTrue(changed.isDefault());
        assertEquals(1, defaultCount(memberId));

        AddressUpdateRequest update = new AddressUpdateRequest();
        update.setAddressName("회사 주소");
        update.setAddressDetail(null);
        var edited = addressService.updateAddress(memberId, second.addressId(), update);
        assertEquals("회사 주소", edited.addressName());
        assertNull(edited.addressDetail());
        assertTrue(edited.isDefault());

        addressService.deleteAddress(memberId, second.addressId());
        assertEquals(1, defaultCount(memberId));
        assertTrue(addressService.getAddress(memberId, third.addressId()).isDefault());
        assertEquals(2, addressService.getAddresses(memberId).size());
    }

    @Test
    @DisplayName("배송지가 없는 회원은 빈 배열을 반환하고 마지막 기본 배송지 삭제를 허용")
    void emptyListAndLastAddressDeletion() {
        Long memberId = createMember();
        assertTrue(addressService.getAddresses(memberId).isEmpty());

        var only = addressService.createAddress(memberId, request("집", false, "06236"));
        addressService.deleteAddress(memberId, only.addressId());

        assertTrue(addressService.getAddresses(memberId).isEmpty());
        assertEquals(0, defaultCount(memberId));
    }

    @Test
    @DisplayName("다른 회원 배송지 접근은 404이며 같은 배송지 별칭과 주소 등록은 허용")
    void memberIsolationAndDuplicateAddressAllowed() {
        Long ownerId = createMember();
        Long otherId = createMember();
        var owned = addressService.createAddress(ownerId, request("집", false, "06236"));
        var duplicate = addressService.createAddress(ownerId, request("집", false, "06236"));
        assertNotEquals(owned.addressId(), duplicate.addressId());

        BusinessException exception = assertThrows(BusinessException.class,
                () -> addressService.getAddress(otherId, owned.addressId()));
        assertEquals(AddressErrorCode.ADDRESS_NOT_FOUND, exception.getErrorCode());

        BusinessException deleteException = assertThrows(BusinessException.class,
                () -> addressService.deleteAddress(otherId, owned.addressId()));
        assertEquals(AddressErrorCode.ADDRESS_NOT_FOUND, deleteException.getErrorCode());
        assertEquals(1, defaultCount(ownerId));
    }

    @Test
    @DisplayName("기본 배송지 직접 해제 실패는 이전 기본 상태를 유지")
    void rejectedUnsetLeavesDefaultUnchanged() {
        Long memberId = createMember();
        var address = addressService.createAddress(memberId, request("집", false, "06236"));
        AddressUpdateRequest update = new AddressUpdateRequest();
        update.setIsDefault(false);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> addressService.updateAddress(memberId, address.addressId(), update));

        assertEquals(AddressErrorCode.DEFAULT_ADDRESS_REQUIRED, exception.getErrorCode());
        assertTrue(addressService.getAddress(memberId, address.addressId()).isDefault());
        assertEquals(1, defaultCount(memberId));
    }

    private Long createMember() {
        jdbcTemplate.update(
                "INSERT INTO members (email, password, nickname) VALUES (?, 'test-hash', '주소테스트')",
                UUID.randomUUID() + "@example.com"
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private int defaultCount(Long memberId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM addresses WHERE member_id = ? AND is_default = TRUE",
                Integer.class,
                memberId
        );
    }

    private static AddressCreateRequest request(String name, boolean isDefault, String postalCode) {
        return new AddressCreateRequest(
                name,
                "홍길동",
                "010-1234-5678",
                postalCode,
                "서울특별시 강남구 테헤란로 123",
                "101동",
                isDefault
        );
    }
}
