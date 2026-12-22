package com.theFit.domain.order.model.dao;

import com.theFit.domain.order.model.dto.OrderAddressSnapshot;
import com.theFit.domain.order.model.dto.OrderCartLine;
import com.theFit.domain.order.model.dto.OrderHeader;
import com.theFit.domain.order.model.dto.OrderItemView;
import com.theFit.domain.order.model.dto.OrderItemWrite;
import com.theFit.domain.order.model.dto.OrderPreviewCandidate;
import com.theFit.domain.order.model.dto.OrderProduct;
import com.theFit.domain.order.model.dto.OrderProductImage;
import com.theFit.domain.order.model.dto.OrderProductOption;
import com.theFit.domain.order.model.dto.OrderStatusRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface OrderDao {

    OrderHeader findByMemberAndRequestId(
            @Param("memberId") Long memberId,
            @Param("orderRequestId") String orderRequestId
    );

    OrderHeader findResponseByMemberAndRequestId(
            @Param("memberId") Long memberId,
            @Param("orderRequestId") String orderRequestId
    );

    OrderProductOption findProductOptionForUpdate(@Param("productOptionId") Long productOptionId);

    OrderProduct findProductForUpdate(@Param("productId") Long productId);

    List<OrderCartLine> findCartLinesByMemberAndIds(
            @Param("memberId") Long memberId,
            @Param("cartItemIds") List<Long> cartItemIds
    );

    OrderCartLine findCartLineForUpdate(
            @Param("memberId") Long memberId,
            @Param("cartItemId") Long cartItemId
    );

    List<OrderPreviewCandidate> findPreviewByCartItemIds(
            @Param("memberId") Long memberId,
            @Param("cartItemIds") List<Long> cartItemIds
    );

    List<OrderPreviewCandidate> findPreviewByProductOptionIds(
            @Param("productOptionIds") List<Long> productOptionIds
    );

    List<OrderProductImage> findPrimaryImagesByProductIds(@Param("productIds") List<Long> productIds);

    OrderAddressSnapshot findAddressByMemberAndId(
            @Param("memberId") Long memberId,
            @Param("addressId") Long addressId
    );

    OrderAddressSnapshot findDefaultAddressByMemberId(@Param("memberId") Long memberId);

    int decrementOptionStockIfAvailable(
            @Param("productOptionId") Long productOptionId,
            @Param("quantity") Integer quantity
    );

    int incrementOptionStockIfSafe(
            @Param("productOptionId") Long productOptionId,
            @Param("quantity") Integer quantity
    );

    int insertOrder(
            @Param("order") OrderHeader order,
            @Param("paymentTimeoutSeconds") Long paymentTimeoutSeconds
    );

    int insertOrderItems(@Param("items") List<OrderItemWrite> items);

    OrderHeader findByIdForUpdate(@Param("orderId") Long orderId);

    List<OrderItemView> findItemsForUpdate(@Param("orderId") Long orderId);

    OrderHeader findByMemberAndOrderNumber(
            @Param("memberId") Long memberId,
            @Param("orderNumber") String orderNumber
    );

    OrderHeader findByMemberAndOrderNumberForUpdate(
            @Param("memberId") Long memberId,
            @Param("orderNumber") String orderNumber
    );

    OrderHeader findByOrderNumberForUpdate(@Param("orderNumber") String orderNumber);

    OrderHeader findByOrderNumber(@Param("orderNumber") String orderNumber);

    OrderStatusRow findStatusByMemberAndOrderNumber(
            @Param("memberId") Long memberId,
            @Param("orderNumber") String orderNumber
    );

    List<OrderItemView> findItemsByOrderId(@Param("orderId") Long orderId);

    String findSuccessfulPaymentMethodByOrderId(@Param("orderId") Long orderId);

    List<Long> findExpiredOrderIds(@Param("limit") Integer limit);

    int markExpired(@Param("orderId") Long orderId);

    int beginPaymentProcessing(@Param("orderId") Long orderId);

    int markPaid(@Param("orderId") Long orderId);

    int markPaymentFailed(@Param("orderId") Long orderId);

    int deleteCartItemIfOrderSnapshotMatches(
            @Param("memberId") Long memberId,
            @Param("cartItemId") Long cartItemId,
            @Param("productOptionId") Long productOptionId,
            @Param("quantity") Integer quantity
    );
}
