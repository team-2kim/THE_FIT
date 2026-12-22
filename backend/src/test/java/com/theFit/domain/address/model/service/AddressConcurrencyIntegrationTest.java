package com.theFit.domain.address.model.service;

import com.theFit.domain.address.model.dto.AddressCreateRequest;
import com.theFit.domain.address.model.dto.AddressResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AddressConcurrencyIntegrationTest {

    @Autowired
    private AddressService addressService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("동일 회원의 최초 배송지 두 건 동시 등록도 기본 배송지를 하나만 유지")
    void concurrentFirstAddressCreationKeepsExactlyOneDefault() throws Exception {
        Long memberId = createMember();

        runTogether(
                () -> addressService.createAddress(memberId, request("집", false)),
                () -> addressService.createAddress(memberId, request("회사", false))
        );

        assertAddressCount(memberId, 2);
        assertDefaultInvariant(memberId);
    }

    @Test
    @DisplayName("서로 다른 배송지를 동시에 기본 배송지로 지정해도 하나만 유지")
    void concurrentDefaultChangesKeepExactlyOneDefault() throws Exception {
        Long memberId = createMember();
        AddressResponse first = addressService.createAddress(memberId, request("집", false));
        AddressResponse second = addressService.createAddress(memberId, request("회사", false));

        runTogether(
                () -> addressService.setDefaultAddress(memberId, first.addressId()),
                () -> addressService.setDefaultAddress(memberId, second.addressId())
        );

        assertAddressCount(memberId, 2);
        assertDefaultInvariant(memberId);
    }

    @Test
    @DisplayName("기본 배송지 삭제와 새 기본 배송지 등록이 동시에 실행돼도 하나만 유지")
    void concurrentDefaultDeleteAndRegistrationKeepExactlyOneDefault() throws Exception {
        Long memberId = createMember();
        AddressResponse currentDefault = addressService.createAddress(memberId, request("집", false));
        addressService.createAddress(memberId, request("회사", false));

        runTogether(
                () -> {
                    addressService.deleteAddress(memberId, currentDefault.addressId());
                    return null;
                },
                () -> addressService.createAddress(memberId, request("새 주소", true))
        );

        assertAddressCount(memberId, 2);
        assertDefaultInvariant(memberId);
    }

    @Test
    @DisplayName("기본 배송지 변경과 기존 기본 배송지 삭제가 동시에 실행돼도 남은 주소가 기본")
    void concurrentDefaultChangeAndDeleteKeepExactlyOneDefault() throws Exception {
        Long memberId = createMember();
        AddressResponse currentDefault = addressService.createAddress(memberId, request("집", false));
        AddressResponse nextDefault = addressService.createAddress(memberId, request("회사", false));

        runTogether(
                () -> addressService.setDefaultAddress(memberId, nextDefault.addressId()),
                () -> {
                    addressService.deleteAddress(memberId, currentDefault.addressId());
                    return null;
                }
        );

        assertAddressCount(memberId, 1);
        assertDefaultInvariant(memberId);
    }

    @Test
    @DisplayName("서로 다른 회원의 최초 배송지는 독립적으로 기본 지정")
    void differentMembersCreateAddressesIndependently() throws Exception {
        Long firstMemberId = createMember();
        Long secondMemberId = createMember();

        runTogether(
                () -> addressService.createAddress(firstMemberId, request("집", false)),
                () -> addressService.createAddress(secondMemberId, request("집", false))
        );

        assertAddressCount(firstMemberId, 1);
        assertAddressCount(secondMemberId, 1);
        assertDefaultInvariant(firstMemberId);
        assertDefaultInvariant(secondMemberId);
    }

    @Test
    @DisplayName("기본 배송지 변경 뒤 트랜잭션에서 실패하면 변경 전 기본값으로 롤백")
    void defaultSwitchRollsBackAfterLaterFailure() {
        Long memberId = createMember();
        AddressResponse first = addressService.createAddress(memberId, request("집", false));
        AddressResponse second = addressService.createAddress(memberId, request("회사", false));

        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            addressService.setDefaultAddress(memberId, second.addressId());
            throw new IllegalStateException("테스트용 후속 실패");
        }));

        assertTrue(addressService.getAddress(memberId, first.addressId()).isDefault());
        assertFalse(addressService.getAddress(memberId, second.addressId()).isDefault());
        assertDefaultInvariant(memberId);
    }

    private <A, B> void runTogether(Callable<A> first, Callable<B> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<A> firstFuture = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("시작 대기 시간 초과");
                return first.call();
            });
            Future<B> secondFuture = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("시작 대기 시간 초과");
                return second.call();
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            firstFuture.get(15, TimeUnit.SECONDS);
            secondFuture.get(15, TimeUnit.SECONDS);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private Long createMember() {
        jdbcTemplate.update(
                "INSERT INTO members (email, password, nickname) VALUES (?, 'test-hash', '주소동시성')",
                UUID.randomUUID() + "@example.com"
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void assertAddressCount(Long memberId, int expected) {
        assertEquals(expected, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM addresses WHERE member_id = ?", Integer.class, memberId
        ));
    }

    private void assertDefaultInvariant(Long memberId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM addresses WHERE member_id = ?", Integer.class, memberId
        );
        Integer defaults = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM addresses WHERE member_id = ? AND is_default = TRUE",
                Integer.class,
                memberId
        );
        assertEquals(count == 0 ? 0 : 1, defaults);
    }

    private static AddressCreateRequest request(String name, boolean isDefault) {
        return new AddressCreateRequest(
                name,
                "홍길동",
                "01012345678",
                "06236",
                "서울특별시 강남구 테헤란로 123",
                null,
                isDefault
        );
    }
}
