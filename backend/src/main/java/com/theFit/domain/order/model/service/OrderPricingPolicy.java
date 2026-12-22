package com.theFit.domain.order.model.service;

import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dto.OrderAmounts;
import com.theFit.domain.order.model.dto.OrderLine;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderPricingPolicy {

    private static final int SHIPPING_FEE = 0;
    private static final long MAX_STORED_AMOUNT = Integer.MAX_VALUE;

    public OrderAmounts calculate(List<OrderLine> items) {
        if (items == null || items.isEmpty()) throw invalidInput();

        long productAmount = 0L;
        try {
            for (OrderLine item : items) {
                if (item.unitPrice() == null || item.unitPrice() < 0
                        || item.quantity() == null || item.quantity() <= 0) {
                    throw invalidInput();
                }
                long itemTotal = itemTotal(item.unitPrice(), item.quantity());
                productAmount = Math.addExact(productAmount, itemTotal);
            }
            ensureStorable(productAmount);
            long total = Math.addExact(productAmount, SHIPPING_FEE);
            ensureStorable(total);
            return new OrderAmounts((int) productAmount, SHIPPING_FEE, (int) total);
        } catch (ArithmeticException exception) {
            throw new BusinessException(OrderErrorCode.ORDER_AMOUNT_OVERFLOW);
        }
    }

    public int itemTotal(Integer unitPrice, Integer quantity) {
        if (unitPrice == null || unitPrice < 0 || quantity == null || quantity <= 0) {
            throw invalidInput();
        }
        try {
            long total = Math.multiplyExact(unitPrice.longValue(), quantity.longValue());
            ensureStorable(total);
            return (int) total;
        } catch (ArithmeticException exception) {
            throw new BusinessException(OrderErrorCode.ORDER_AMOUNT_OVERFLOW);
        }
    }

    private void ensureStorable(long amount) {
        if (amount < 0 || amount > MAX_STORED_AMOUNT) {
            throw new BusinessException(OrderErrorCode.ORDER_AMOUNT_OVERFLOW);
        }
    }

    private BusinessException invalidInput() {
        return new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
