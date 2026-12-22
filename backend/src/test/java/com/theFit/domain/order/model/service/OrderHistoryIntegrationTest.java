package com.theFit.domain.order.model.service;

import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.global.exception.BusinessException;
import com.theFit.domain.order.exception.OrderErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class OrderHistoryIntegrationTest {
    @Autowired private OrderService orderService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    @DisplayName("주문 목록은 여러 주문 상품을 한 주문으로 묶고 페이지 및 금액 정보를 반환")
    void returnsPagedOrdersWithBatchedItemSnapshots() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(12000);
        Long firstOption = f.createOption(productId, "M", 8, true);
        Long secondOption = f.createOption(productId, "L", 8, true);
        Long thirdOption = f.createOption(productId, "S", 8, true);
        Long addressId = f.createAddress(memberId);
        f.addPrimaryImage(productId, "https://images.example.test/order.jpg");
        var order = orderService.create(memberId, new OrderCreateRequest(UUID.randomUUID().toString(),
                OrderType.DIRECT, null, List.of(new OrderItemRequest(firstOption, 1),
                new OrderItemRequest(secondOption, 2)), addressId, null, 36000)).order();
        var newerOrder = orderService.create(memberId, direct(thirdOption, addressId, 12000)).order();
        Long otherMember = f.createMember();
        Long otherAddress = f.createAddress(otherMember);
        Long otherOption = f.createOption(productId, "XL", 3, true);
        orderService.create(otherMember, direct(otherOption, otherAddress, 12000));

        var page = orderService.listOrders(memberId, 1, 10, null, null, null);
        assertEquals(2, page.totalElements());
        assertEquals(1, page.totalPages());
        assertFalse(page.hasNext());
        assertEquals(newerOrder.orderNumber(), page.items().getFirst().orderNumber());
        var groupedOrder = page.items().stream().filter(item -> item.orderNumber().equals(order.orderNumber())).findFirst().orElseThrow();
        assertEquals(2, groupedOrder.itemCount());
        assertEquals(3L, groupedOrder.totalQuantity());
        assertEquals(36000, groupedOrder.totalAmount());
        assertEquals("https://images.example.test/order.jpg", groupedOrder.items().getFirst().imageUrl());
        var firstPage = orderService.listOrders(memberId, 1, 1, null, null, null);
        var secondPage = orderService.listOrders(memberId, 2, 1, null, null, null);
        assertTrue(firstPage.hasNext());
        assertEquals(newerOrder.orderNumber(), firstPage.items().getFirst().orderNumber());
        assertEquals(order.orderNumber(), secondPage.items().getFirst().orderNumber());
    }

    @Test
    @DisplayName("날짜 필터는 서울 날짜 경계를 UTC DB 구간으로 변환하고 실패 주문은 명시 필터에서만 노출")
    void filtersKoreanDateBoundariesAndHiddenStatuses() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(10000);
        Long addressId = f.createAddress(memberId);
        Long first = f.createOption(productId, "S", 4, true);
        Long second = f.createOption(productId, "M", 4, true);
        Long third = f.createOption(productId, "L", 4, true);
        var before = orderService.create(memberId, direct(first, addressId)).order();
        var included = orderService.create(memberId, direct(second, addressId)).order();
        var outside = orderService.create(memberId, direct(third, addressId)).order();
        jdbc.update("UPDATE orders SET created_at = '2026-12-21 14:59:59' WHERE order_id = ?", before.orderId());
        jdbc.update("UPDATE orders SET created_at = '2026-12-21 15:00:00' WHERE order_id = ?", included.orderId());
        jdbc.update("UPDATE orders SET created_at = '2026-12-22 15:00:00' WHERE order_id = ?", outside.orderId());
        jdbc.update("UPDATE orders SET order_status = 'EXPIRED' WHERE order_id = ?", outside.orderId());

        var datePage = orderService.listOrders(memberId, 1, 10, null,
                LocalDate.parse("2026-12-22"), LocalDate.parse("2026-12-22"));
        assertEquals(1, datePage.totalElements());
        assertEquals(included.orderNumber(), datePage.items().getFirst().orderNumber());
        var expired = orderService.listOrders(memberId, 1, 10, "EXPIRED", null, null);
        assertEquals(1, expired.totalElements());
        assertEquals(outside.orderNumber(), expired.items().getFirst().orderNumber());
        assertThrows(BusinessException.class, () -> orderService.listOrders(memberId, 1, 51, null, null, null));
        assertThrows(BusinessException.class,
                () -> orderService.listOrders(memberId, 1, 10, null,
                        LocalDate.parse("2026-12-23"), LocalDate.parse("2026-12-22")));
    }

    @Test
    @DisplayName("배송 정보 미생성과 타 회원 주문은 구분하고 주문 상세에는 배송 스냅샷을 포함")
    void deliveryLookupSeparatesMissingDeliveryFromForeignOrder() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long anotherMemberId = f.createMember();
        Long productId = f.createProduct(10000);
        Long optionId = f.createOption(productId, "FREE", 3, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId)).order();

        BusinessException noDelivery = assertThrows(BusinessException.class,
                () -> orderService.getDelivery(memberId, order.orderNumber()));
        BusinessException foreign = assertThrows(BusinessException.class,
                () -> orderService.getDelivery(anotherMemberId, order.orderNumber()));
        assertEquals(OrderErrorCode.DELIVERY_NOT_FOUND, noDelivery.getErrorCode());
        assertEquals(OrderErrorCode.ORDER_NOT_FOUND, foreign.getErrorCode());
        assertNull(orderService.getOrder(memberId, order.orderNumber()).deliveryStatus());
    }

    @Test
    @DisplayName("배송 중 주문 상세 및 배송 조회는 운송장과 UTC 발송 시각을 반환")
    void returnsExistingDeliveryDetails() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(10000);
        Long optionId = f.createOption(productId, "FREE", 3, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId)).order();
        jdbc.update("INSERT INTO deliveries (order_id, delivery_status, carrier, tracking_number, " +
                "shipped_at, delivered_at) VALUES (?, 'SHIPPING', '테스트택배', '1234567890', " +
                "'2026-12-22 04:00:00', NULL)", order.orderId());
        var detail = orderService.getOrder(memberId, order.orderNumber());
        var delivery = orderService.getDelivery(memberId, order.orderNumber());
        assertEquals("테스트택배", detail.carrier());
        assertEquals("1234567890", delivery.trackingNumber());
        assertEquals("SHIPPING", delivery.deliveryStatus().name());
        assertEquals("2026-12-22T04:00:00Z", delivery.shippedAt().toString());
    }

    private OrderCreateRequest direct(Long optionId, Long addressId) {
        return direct(optionId, addressId, 10000);
    }

    private OrderCreateRequest direct(Long optionId, Long addressId, int price) {
        return new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.DIRECT, null,
                List.of(new OrderItemRequest(optionId, 1)), addressId, null, price);
    }
}
