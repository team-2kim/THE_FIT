package com.theFit.domain.order.model.service;

import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderPreviewRequest;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class OrderServiceIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("DIRECT 미리보기는 최신 가격과 배송지를 반환하고 재고를 변경하지 않음")
    void previewUsesCurrentPriceWithoutReservingStock() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(24000);
        Long optionId = fixtures.createOption(productId, "M", 5, true);
        fixtures.addPrimaryImage(productId, "https://images.example.test/shirt.jpg");
        int productStockBefore = jdbcTemplate.queryForObject(
                "SELECT stock_quantity FROM products WHERE product_id = ?", Integer.class, productId
        );

        var preview = orderService.preview(memberId, new OrderPreviewRequest(
                OrderType.DIRECT, null, List.of(new OrderItemRequest(optionId, 2))
        ));

        assertEquals(1, preview.items().size());
        assertEquals("https://images.example.test/shirt.jpg", preview.items().getFirst().imageUrl());
        assertEquals(48000, preview.totalProductAmount());
        assertEquals(0, preview.shippingFee());
        assertEquals(48000, preview.totalAmount());
        assertNull(preview.defaultAddress());
        assertEquals(5, fixtures.stock(optionId));
        assertEquals(productStockBefore, jdbcTemplate.queryForObject(
                "SELECT stock_quantity FROM products WHERE product_id = ?", Integer.class, productId
        ));
        assertEquals(0, fixtures.orderCount(memberId));
    }

    @Test
    @DisplayName("DIRECT 주문은 옵션 재고를 선차감하고 상품·배송지 정보를 주문 시점 스냅샷으로 유지")
    void directOrderReservesStockAndKeepsSnapshots() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(19000);
        Long optionId = fixtures.createOption(productId, "250", 4, true);
        Long addressId = fixtures.createAddress(memberId);
        fixtures.addPrimaryImage(productId, "https://images.example.test/shoes.jpg");

        var result = orderService.create(memberId, directRequest(UUID.randomUUID(), optionId, addressId, 2, 38000));

        assertFalse(result.replayed());
        assertEquals(OrderStatus.PENDING_PAYMENT, result.order().orderStatus());
        assertTrue(result.order().orderNumber().startsWith("TF-"));
        assertEquals(2, fixtures.stock(optionId));
        assertTrue(result.order().paymentExpiresAt().isAfter(result.order().createdAt()));

        jdbcTemplate.update("UPDATE products SET product_name = '변경 상품', price = 99000 WHERE product_id = ?", productId);
        jdbcTemplate.update("UPDATE addresses SET address = '변경 배송 주소' WHERE address_id = ?", addressId);
        jdbcTemplate.update("UPDATE product_images SET image_url = 'https://images.example.test/new.jpg' WHERE product_id = ?", productId);

        var detail = orderService.getOrder(memberId, result.order().orderNumber());
        assertTrue(detail.items().getFirst().productName().startsWith("주문 통합 테스트"));
        assertEquals("https://images.example.test/shoes.jpg", detail.items().getFirst().imageUrl());
        assertEquals(19000, detail.items().getFirst().unitPrice());
        assertEquals(2, detail.items().getFirst().quantity());
        assertEquals("서울특별시 테스트 주소", detail.address());
        assertEquals("홍길동", detail.recipientName());
        assertEquals(38000, detail.totalAmount());
    }

    @Test
    @DisplayName("UTC MySQL DATETIME은 주문 API Instant로 9시간 중복 변환 없이 반환")
    void orderResponseTimesMatchUtcDatabaseValuesAndTenMinuteExpiry() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(12000);
        Long optionId = fixtures.createOption(productId, "FREE", 2, true);
        Long addressId = fixtures.createAddress(memberId);

        assertEquals("+00:00", jdbcTemplate.queryForObject("SELECT @@session.time_zone", String.class));
        var created = orderService.create(memberId,
                directRequest(UUID.randomUUID(), optionId, addressId, 1, 12000)).order();

        LocalDateTime savedCreatedAt = jdbcTemplate.queryForObject(
                "SELECT created_at FROM orders WHERE order_id = ?", LocalDateTime.class, created.orderId()
        );
        LocalDateTime savedExpiresAt = jdbcTemplate.queryForObject(
                "SELECT payment_expires_at FROM orders WHERE order_id = ?", LocalDateTime.class, created.orderId()
        );
        LocalDateTime savedItemCreatedAt = jdbcTemplate.queryForObject(
                "SELECT created_at FROM order_items WHERE order_id = ?", LocalDateTime.class, created.orderId()
        );
        assertNotNull(savedCreatedAt);
        assertNotNull(savedExpiresAt);
        assertNotNull(savedItemCreatedAt);
        assertEquals(savedCreatedAt.toInstant(ZoneOffset.UTC), created.createdAt());
        assertEquals(savedExpiresAt.toInstant(ZoneOffset.UTC), created.paymentExpiresAt());
        assertEquals(Duration.ofSeconds(600), Duration.between(created.createdAt(), created.paymentExpiresAt()));

        var detail = orderService.getOrder(memberId, created.orderNumber());
        var status = orderService.getStatus(memberId, created.orderNumber());
        assertEquals(created.createdAt(), detail.createdAt());
        assertEquals(savedItemCreatedAt.toInstant(ZoneOffset.UTC), detail.items().getFirst().createdAt());
        assertEquals(created.paymentExpiresAt(), detail.paymentExpiresAt());
        assertNull(detail.paidAt());
        assertEquals(created.paymentExpiresAt(), status.paymentExpiresAt());
        assertNull(status.paidAt());
    }

    @Test
    @DisplayName("CART 주문은 잠금 후 현재 장바구니 수량을 스냅샷하고 장바구니를 삭제하지 않음")
    void cartOrderTracksSourceItemAndKeepsCart() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(12000);
        Long optionId = fixtures.createOption(productId, "L", 8, true);
        Long addressId = fixtures.createAddress(memberId);
        Long cartItemId = fixtures.createCartItem(memberId, optionId, 3);

        var result = orderService.create(memberId, new OrderCreateRequest(
                UUID.randomUUID().toString(), OrderType.CART, List.of(cartItemId), null,
                addressId, " 문 앞 ", 36000
        ));

        assertEquals(5, fixtures.stock(optionId));
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT quantity FROM cart_items WHERE cart_item_id = ?", Integer.class, cartItemId
        ));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_items WHERE order_id = ? AND source_cart_item_id = ?",
                Integer.class, result.order().orderId(), cartItemId
        ));
        assertEquals("문 앞", orderService.getOrder(memberId, result.order().orderNumber()).deliveryRequest());
    }

    @Test
    @DisplayName("같은 멱등 요청은 재고가 소진된 뒤에도 기존 주문을 반환하고 다른 본문은 거절")
    void idempotentRetryReturnsExistingOrderWithoutSecondDeduction() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(30000);
        Long optionId = fixtures.createOption(productId, "FREE", 1, true);
        Long addressId = fixtures.createAddress(memberId);
        UUID requestId = UUID.randomUUID();
        OrderCreateRequest request = directRequest(requestId, optionId, addressId, 1, 30000);

        var first = orderService.create(memberId, request);
        var retry = orderService.create(memberId, request);

        assertFalse(first.replayed());
        assertTrue(retry.replayed());
        assertEquals(first.order().orderId(), retry.order().orderId());
        assertEquals(first.order().orderNumber(), retry.order().orderNumber());
        assertEquals(0, fixtures.stock(optionId));
        assertEquals(1, fixtures.orderCount(memberId));

        OrderCreateRequest differentRequest = new OrderCreateRequest(
                request.orderRequestId(), OrderType.DIRECT, null,
                List.of(new OrderItemRequest(optionId, 1)), addressId, null, 29999
        );
        BusinessException exception = assertThrows(BusinessException.class,
                () -> orderService.create(memberId, differentRequest));
        assertEquals(OrderErrorCode.ORDER_REQUEST_CONFLICT, exception.getErrorCode());
        assertEquals(0, fixtures.stock(optionId));
        assertEquals(1, fixtures.orderCount(memberId));
    }

    @Test
    @DisplayName("회원과 요청 ID로 기존 주문을 읽기 전용 조회하고 만료 주문도 찾음")
    void requestIdLookupIsMemberScopedAndDoesNotChangeOrderOrStock() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long anotherMemberId = fixtures.createMember();
        Long productId = fixtures.createProduct(27000);
        Long optionId = fixtures.createOption(productId, "M", 4, true);
        Long addressId = fixtures.createAddress(memberId);
        UUID requestId = UUID.randomUUID();
        var created = orderService.create(memberId, directRequest(requestId, optionId, addressId, 2, 54000));
        jdbcTemplate.update("UPDATE orders SET order_status = 'EXPIRED' WHERE order_id = ?", created.order().orderId());

        int stockBeforeLookup = fixtures.stock(optionId);
        int ordersBeforeLookup = fixtures.orderCount(memberId);
        var recovered = orderService.getByRequestId(memberId, requestId.toString());

        assertEquals(created.order().orderId(), recovered.orderId());
        assertEquals(created.order().orderNumber(), recovered.orderNumber());
        assertEquals(OrderStatus.EXPIRED, recovered.orderStatus());
        assertEquals(stockBeforeLookup, fixtures.stock(optionId));
        assertEquals(ordersBeforeLookup, fixtures.orderCount(memberId));
        var foreignOrder = assertThrows(com.theFit.global.exception.BusinessException.class,
                () -> orderService.getByRequestId(anotherMemberId, requestId.toString()));
        var missingOrder = assertThrows(com.theFit.global.exception.BusinessException.class,
                () -> orderService.getByRequestId(memberId, UUID.randomUUID().toString()));
        assertEquals("ORDER_NOT_FOUND", foreignOrder.getErrorCode().getCode());
        assertEquals("ORDER_NOT_FOUND", missingOrder.getErrorCode().getCode());
    }

    @Test
    @DisplayName("미리보기 이후 가격 변경은 주문 생성을 거절하고 재고를 그대로 둠")
    void changedPriceRejectsOrderBeforeStockWrite() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(16000);
        Long optionId = fixtures.createOption(productId, "S", 7, true);
        Long addressId = fixtures.createAddress(memberId);
        jdbcTemplate.update("UPDATE products SET price = 17000 WHERE product_id = ?", productId);

        BusinessException exception = assertThrows(BusinessException.class, () -> orderService.create(
                memberId,
                directRequest(UUID.randomUUID(), optionId, addressId, 2, 32000)
        ));

        assertEquals(OrderErrorCode.ORDER_TOTAL_CHANGED, exception.getErrorCode());
        assertEquals(7, fixtures.stock(optionId));
        assertEquals(0, fixtures.orderCount(memberId));
    }

    @Test
    @DisplayName("타 회원 배송지와 장바구니 항목은 주문에 사용할 수 없음")
    void rejectsAnotherMembersAddressAndCartItem() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long ownerId = fixtures.createMember();
        Long otherMemberId = fixtures.createMember();
        Long productId = fixtures.createProduct(10000);
        Long optionId = fixtures.createOption(productId, "M", 4, true);
        Long ownerAddressId = fixtures.createAddress(ownerId);
        Long ownAddressId = fixtures.createAddress(otherMemberId);
        Long cartItemId = fixtures.createCartItem(ownerId, optionId, 1);

        BusinessException addressException = assertThrows(BusinessException.class, () -> orderService.create(
                otherMemberId,
                new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.DIRECT, null,
                        List.of(new OrderItemRequest(optionId, 1)), ownerAddressId, null, 10000)
        ));
        assertEquals(OrderErrorCode.ORDER_ADDRESS_NOT_FOUND, addressException.getErrorCode());

        BusinessException cartException = assertThrows(BusinessException.class, () -> orderService.create(
                otherMemberId,
                new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.CART, List.of(cartItemId), null,
                        ownAddressId, null, 10000)
        ));
        assertEquals(OrderErrorCode.ORDER_CART_ITEM_NOT_FOUND, cartException.getErrorCode());
        assertEquals(4, fixtures.stock(optionId));
        assertEquals(0, fixtures.orderCount(otherMemberId));
    }

    @Test
    @DisplayName("판매 중단 상품과 비활성 옵션은 주문에 포함할 수 없음")
    void rejectsUnavailableProductAndOption() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long offSaleProductId = fixtures.createProduct(10000);
        Long offSaleOptionId = fixtures.createOption(offSaleProductId, "M", 4, true);
        Long addressId = fixtures.createAddress(memberId);
        jdbcTemplate.update("UPDATE products SET status = 'OFF_SALE' WHERE product_id = ?", offSaleProductId);

        BusinessException offSale = assertThrows(BusinessException.class, () -> orderService.preview(
                memberId, new OrderPreviewRequest(OrderType.DIRECT, null,
                        List.of(new OrderItemRequest(offSaleOptionId, 1)))
        ));
        assertEquals(CartErrorCode.PRODUCT_NOT_ON_SALE, offSale.getErrorCode());

        Long activeProductId = fixtures.createProduct(10000);
        Long inactiveOptionId = fixtures.createOption(activeProductId, "L", 4, false);
        BusinessException inactive = assertThrows(BusinessException.class, () -> orderService.create(
                memberId, directRequest(UUID.randomUUID(), inactiveOptionId, addressId, 1, 10000)
        ));
        assertEquals(CartErrorCode.PRODUCT_OPTION_INACTIVE, inactive.getErrorCode());
        assertEquals(4, fixtures.stock(inactiveOptionId));
    }

    @Test
    @DisplayName("INT 금액 범위를 초과하는 상품 합계는 저장 전에 거절")
    void rejectsOrderAmountOutsideIntRange() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(Integer.MAX_VALUE);
        Long optionId = fixtures.createOption(productId, "XL", 2, true);

        BusinessException exception = assertThrows(BusinessException.class, () -> orderService.preview(
                memberId,
                new OrderPreviewRequest(OrderType.DIRECT, null,
                        List.of(new OrderItemRequest(optionId, 2)))
        ));

        assertEquals(OrderErrorCode.ORDER_AMOUNT_OVERFLOW, exception.getErrorCode());
        assertEquals(2, fixtures.stock(optionId));
    }

    @Test
    @DisplayName("본인이 아닌 회원의 주문번호와 없는 주문번호는 동일한 404")
    void hidesOtherMembersOrder() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long otherMemberId = fixtures.createMember();
        Long productId = fixtures.createProduct(10000);
        Long optionId = fixtures.createOption(productId, "M", 2, true);
        Long addressId = fixtures.createAddress(memberId);
        var created = orderService.create(memberId, directRequest(UUID.randomUUID(), optionId, addressId, 1, 10000));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> orderService.getOrder(otherMemberId, created.order().orderNumber()));
        assertEquals(OrderErrorCode.ORDER_NOT_FOUND, exception.getErrorCode());
        assertEquals(OrderStatus.PENDING_PAYMENT,
                orderService.getStatus(memberId, created.order().orderNumber()).orderStatus());
    }

    private static OrderCreateRequest directRequest(
            UUID requestId,
            Long optionId,
            Long addressId,
            int quantity,
            int expectedAmount
    ) {
        return new OrderCreateRequest(
                requestId.toString(),
                OrderType.DIRECT,
                null,
                List.of(new OrderItemRequest(optionId, quantity)),
                addressId,
                null,
                expectedAmount
        );
    }
}
