package com.theFit.domain.order.model.dao;

import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.domain.order.model.service.OrderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class OrderDaoIntegrationTest {

    @Autowired
    private OrderDao orderDao;

    @Autowired
    private OrderService orderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("옵션 재고 조건부 차감은 부족 재고를 거절하고 비활성 옵션 재고 복구를 허용")
    void conditionalStockUpdatesUseOptionInventory() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long productId = fixtures.createProduct(3000);
        Long optionId = fixtures.createOption(productId, "S", 2, true);

        assertEquals(0, orderDao.decrementOptionStockIfAvailable(optionId, 3));
        assertEquals(2, fixtures.stock(optionId));
        assertEquals(1, orderDao.decrementOptionStockIfAvailable(optionId, 1));
        jdbcTemplate.update("UPDATE product_options SET is_active = FALSE WHERE product_option_id = ?", optionId);
        assertEquals(1, orderDao.incrementOptionStockIfSafe(optionId, 1));
        assertEquals(2, fixtures.stock(optionId));

        assertEquals(0, orderDao.incrementOptionStockIfSafe(optionId, Integer.MAX_VALUE));
        assertEquals(2, fixtures.stock(optionId));
    }

    @Test
    @DisplayName("만료 대상 조회 및 상태 조건부 갱신은 중복 전이를 차단")
    void expirationQueriesOnlyTransitionPendingExpiredOrders() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(4000);
        Long optionId = fixtures.createOption(productId, "M", 2, true);
        Long addressId = fixtures.createAddress(memberId);
        var order = orderService.create(memberId, new OrderCreateRequest(UUID.randomUUID().toString(),
                OrderType.DIRECT, null, List.of(new OrderItemRequest(optionId, 1)), addressId, null, 4000));
        jdbcTemplate.update("UPDATE orders SET payment_expires_at = DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 1 SECOND) " +
                "WHERE order_id = ?", order.order().orderId());

        assertTrue(orderDao.findExpiredOrderIds(10).contains(order.order().orderId()));
        assertEquals(1, orderDao.markExpired(order.order().orderId()));
        assertEquals(0, orderDao.markExpired(order.order().orderId()));
        assertEquals(0, orderDao.beginPaymentProcessing(order.order().orderId()));
    }

    @Test
    @DisplayName("MySQL UNIQUE 및 CHECK 제약이 주문 상세 중복과 잘못된 수량을 차단")
    void orderItemUniqueAndCheckConstraintsAreEnforcedByMysql() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(4000);
        Long optionId = fixtures.createOption(productId, "M", 2, true);
        Long addressId = fixtures.createAddress(memberId);
        var result = orderService.create(memberId, new OrderCreateRequest(UUID.randomUUID().toString(),
                OrderType.DIRECT, null, List.of(new OrderItemRequest(optionId, 1)), addressId, null, 4000));

        assertThrows(DataAccessException.class, () -> jdbcTemplate.update("""
                INSERT INTO order_items (
                    order_id, product_option_id, product_name, color, size,
                    unit_price, quantity, total_price
                ) VALUES (?, ?, '잘못된 수량', 'DEFAULT', 'M', 4000, 0, 0)
                """, result.order().orderId(), optionId));

        assertThrows(DataAccessException.class, () -> jdbcTemplate.update("""
                INSERT INTO order_items (
                    order_id, product_option_id, product_name, color, size,
                    unit_price, quantity, total_price
                ) VALUES (?, ?, '중복 옵션', 'DEFAULT', 'M', 4000, 1, 4000)
                """, result.order().orderId(), optionId));
    }
}
