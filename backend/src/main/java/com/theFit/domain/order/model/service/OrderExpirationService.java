package com.theFit.domain.order.model.service;

import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dao.OrderDao;
import com.theFit.domain.order.model.dto.OrderHeader;
import com.theFit.domain.order.model.dto.OrderItemView;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.payment.model.dao.PaymentDao;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderExpirationService {

    private final OrderDao orderDao;
    private final PaymentDao paymentDao;

    /**
     * Expires one order in an independent transaction. The order row serializes this work
     * with retries and the internal payment-entry transition.
     */
    @Transactional
    public boolean expireOrder(Long orderId) {
        OrderHeader order = orderDao.findByIdForUpdate(orderId);
        if (order == null || order.getOrderStatus() != OrderStatus.PENDING_PAYMENT) return false;

        List<OrderItemView> items = orderDao.findItemsForUpdate(orderId).stream()
                .sorted(Comparator.comparing(OrderItemView::getProductOptionId))
                .toList();
        if (orderDao.markExpired(orderId) != 1) return false;
        paymentDao.markReadyExpiredForOrder(orderId);

        for (OrderItemView item : items) {
            int updated = orderDao.incrementOptionStockIfSafe(
                    item.getProductOptionId(),
                    item.getQuantity()
            );
            if (updated != 1) {
                throw new BusinessException(OrderErrorCode.ORDER_INVENTORY_RESTORE_OVERFLOW);
            }
        }
        return true;
    }

    /** Internal hand-off used later by a payment adapter; no external payment call is made here. */
    @Transactional
    public boolean beginPaymentProcessing(Long orderId) {
        OrderHeader order = orderDao.findByIdForUpdate(orderId);
        if (order == null || order.getOrderStatus() != OrderStatus.PENDING_PAYMENT) return false;
        return orderDao.beginPaymentProcessing(orderId) == 1;
    }
}
