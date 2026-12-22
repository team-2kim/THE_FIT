package com.theFit.domain.order.model.service;

import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dto.OrderLine;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OrderPricingPolicyTest {

    private final OrderPricingPolicy policy = new OrderPricingPolicy();

    @Test
    @DisplayName("상품 합계와 0원 배송비를 안전하게 계산")
    void calculatesProductAndShippingAmounts() {
        var amounts = policy.calculate(List.of(
                line(39000, 2),
                line(64800, 1)
        ));

        assertEquals(142800, amounts.totalProductAmount());
        assertEquals(0, amounts.shippingFee());
        assertEquals(142800, amounts.totalAmount());
    }

    @Test
    @DisplayName("INT 합계 범위를 초과하면 주문 금액 오류")
    void rejectsIntOverflow() {
        BusinessException exception = assertThrows(BusinessException.class,
                () -> policy.calculate(List.of(line(Integer.MAX_VALUE, 2))));
        assertEquals(OrderErrorCode.ORDER_AMOUNT_OVERFLOW, exception.getErrorCode());
    }

    private static OrderLine line(int price, int quantity) {
        return new OrderLine(null, 1L, 1L, "테스트 상품", null, "DEFAULT", "M",
                price, quantity, 0);
    }
}
