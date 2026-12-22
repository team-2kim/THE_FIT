package com.theFit.domain.order.model.service;

import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dao.OrderDao;
import com.theFit.domain.order.model.dao.DeliveryDao;
import com.theFit.domain.order.model.dao.OrderCancellationDao;
import com.theFit.domain.order.model.dto.OrderAddressSnapshot;
import com.theFit.domain.order.model.dto.OrderAmounts;
import com.theFit.domain.order.model.dto.OrderCartLine;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderCreateResponse;
import com.theFit.domain.order.model.dto.OrderCreateResult;
import com.theFit.domain.order.model.dto.OrderDetailItemResponse;
import com.theFit.domain.order.model.dto.OrderDetailResponse;
import com.theFit.domain.order.model.dto.OrderHeader;
import com.theFit.domain.order.model.dto.OrderCancellation;
import com.theFit.domain.order.model.dto.CancellationStatus;
import com.theFit.domain.order.model.dto.Delivery;
import com.theFit.domain.order.model.dto.DeliveryStatus;
import com.theFit.domain.order.model.dto.OrderDeliveryResponse;
import com.theFit.domain.order.model.dto.OrderHistoryEntry;
import com.theFit.domain.order.model.dto.OrderHistoryItem;
import com.theFit.domain.order.model.dto.OrderHistoryItemView;
import com.theFit.domain.order.model.dto.OrderHistoryResponse;
import com.theFit.domain.order.model.dto.OrderHistoryRow;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderItemWrite;
import com.theFit.domain.order.model.dto.OrderLine;
import com.theFit.domain.order.model.dto.OrderPreviewCandidate;
import com.theFit.domain.order.model.dto.OrderPreviewItemResponse;
import com.theFit.domain.order.model.dto.OrderPreviewRequest;
import com.theFit.domain.order.model.dto.OrderPreviewResponse;
import com.theFit.domain.order.model.dto.OrderProduct;
import com.theFit.domain.order.model.dto.OrderProductImage;
import com.theFit.domain.order.model.dto.OrderProductOption;
import com.theFit.domain.order.model.dto.OrderRequestRules;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.order.model.dto.OrderStatusResponse;
import com.theFit.domain.order.model.dto.OrderStatusRow;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.domain.order.model.dto.OrderUtcTime;
import com.theFit.domain.member.exception.MemberErrorCode;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderDao orderDao;
    private final DeliveryDao deliveryDao;
    private final OrderCancellationDao cancellationDao;
    private final MemberDao memberDao;
    private final ProductImageService productImageService;
    private final OrderPricingPolicy pricingPolicy;

    @Value("${app.order.payment-timeout:10m}")
    private java.time.Duration paymentTimeout;

    @Override
    @Transactional(readOnly = true)
    public OrderPreviewResponse preview(Long memberId, OrderPreviewRequest request) {
        requireMember(memberId);
        requireValidSelection(request == null ? null : request.orderType(),
                request == null ? null : request.cartItemIds(), request == null ? null : request.items());

        List<OrderLine> lines = request.orderType() == OrderType.CART
                ? previewCart(memberId, request.cartItemIds())
                : previewDirect(request.items());
        OrderAmounts amounts = pricingPolicy.calculate(lines);
        OrderAddressSnapshot defaultAddress = orderDao.findDefaultAddressByMemberId(memberId);
        List<OrderPreviewItemResponse> items = lines.stream()
                .map(line -> OrderPreviewItemResponse.from(
                        line,
                        productImageService.resolveImageUrl(line.imageKey())
                ))
                .toList();

        return new OrderPreviewResponse(
                items,
                amounts.totalProductAmount(),
                amounts.shippingFee(),
                amounts.totalAmount(),
                defaultAddress
        );
    }

    @Override
    @Transactional
    public OrderCreateResult create(Long memberId, OrderCreateRequest request) {
        requireMember(memberId);
        validateCreateRequest(request);
        String normalizedRequestId = UUID.fromString(request.orderRequestId()).toString().toLowerCase(Locale.ROOT);
        String fingerprint = OrderRequestFingerprint.create(request);

        // Address writes and all order creates for one member share the existing member-row lock.
        // This serializes first-use idempotency checks before any stock or cart lock is acquired.
        if (memberDao.lockById(memberId) == null) {
            throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
        }

        // Member-row locking serializes this member's creates. A locking lookup here would
        // gap-lock a missing unique key and can deadlock against another member inserting orders.
        OrderHeader existing = orderDao.findByMemberAndRequestId(memberId, normalizedRequestId);
        if (existing != null) {
            if (!fingerprint.equals(existing.getRequestFingerprint())) {
                throw new BusinessException(OrderErrorCode.ORDER_REQUEST_CONFLICT);
            }
            return new OrderCreateResult(toCreateResponse(existing), true);
        }

        OrderAddressSnapshot address = orderDao.findAddressByMemberAndId(memberId, request.addressId());
        if (address == null) throw new BusinessException(OrderErrorCode.ORDER_ADDRESS_NOT_FOUND);

        List<OrderCartLine> cartSnapshot = request.orderType() == OrderType.CART
                ? readSelectedCartLines(memberId, request.cartItemIds())
                : List.of();
        List<OrderLine> lines = lockAndBuildCurrentLines(request, cartSnapshot);
        OrderAmounts amounts = pricingPolicy.calculate(lines);
        if (!amounts.totalAmount().equals(request.expectedTotalAmount())) {
            throw new BusinessException(OrderErrorCode.ORDER_TOTAL_CHANGED);
        }

        // All validation completes before writes. Options are updated in ascending ID order;
        // any later SQL failure rolls stock, header and items back in this transaction.
        for (Long productOptionId : lines.stream()
                .map(OrderLine::productOptionId)
                .sorted()
                .toList()) {
            OrderLine line = lines.stream()
                    .filter(item -> item.productOptionId().equals(productOptionId))
                    .findFirst()
                    .orElseThrow();
            if (orderDao.decrementOptionStockIfAvailable(productOptionId, line.quantity()) != 1) {
                throw new BusinessException(CartErrorCode.INSUFFICIENT_STOCK);
            }
        }

        OrderHeader order = new OrderHeader();
        order.setOrderNumber("TF-" + UUID.randomUUID().toString().replace("-", ""));
        order.setOrderRequestId(normalizedRequestId);
        order.setRequestFingerprint(fingerprint);
        order.setMemberId(memberId);
        order.setOrderType(request.orderType());
        order.setOrderStatus(OrderStatus.PENDING_PAYMENT);
        order.setTotalProductAmount(amounts.totalProductAmount());
        order.setShippingFee(amounts.shippingFee());
        order.setTotalAmount(amounts.totalAmount());
        order.setRecipientName(address.getRecipientName());
        order.setRecipientPhone(address.getRecipientPhone());
        order.setPostalCode(address.getPostalCode());
        order.setAddress(address.getAddress());
        order.setAddressDetail(address.getAddressDetail());
        order.setDeliveryRequest(normalizeDeliveryRequest(request.deliveryRequest()));

        long paymentTimeoutSeconds = paymentTimeout.toSeconds();
        if (paymentTimeoutSeconds <= 0) throw new IllegalStateException("app.order.payment-timeout must be positive");
        if (orderDao.insertOrder(order, paymentTimeoutSeconds) != 1) {
            throw new BusinessException(CommonErrorCode.CONFLICT);
        }

        List<OrderItemWrite> itemWrites = lines.stream()
                .map(line -> new OrderItemWrite(
                        order.getOrderId(),
                        line.productOptionId(),
                        line.cartItemId(),
                        line.productName(),
                        line.imageKey(),
                        line.color(),
                        line.size(),
                        line.unitPrice(),
                        line.quantity(),
                        line.totalPrice()
                ))
                .toList();
        if (orderDao.insertOrderItems(itemWrites) != itemWrites.size()) {
            throw new BusinessException(CommonErrorCode.CONFLICT);
        }

        OrderHeader created = orderDao.findByMemberAndOrderNumber(memberId, order.getOrderNumber());
        if (created == null) throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        return new OrderCreateResult(toCreateResponse(created), false);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderCreateResponse getByRequestId(Long memberId, String orderRequestId) {
        requireMember(memberId);
        String normalizedRequestId;
        try {
            normalizedRequestId = UUID.fromString(orderRequestId).toString().toLowerCase(Locale.ROOT);
            if (!normalizedRequestId.equals(orderRequestId.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Non-canonical UUID");
            }
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        OrderHeader order = orderDao.findResponseByMemberAndRequestId(memberId, normalizedRequestId);
        if (order == null) throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        return toCreateResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderDetailResponse getOrder(Long memberId, String orderNumber) {
        requireMember(memberId);
        requireOrderNumber(orderNumber);
        OrderHeader order = orderDao.findByMemberAndOrderNumber(memberId, orderNumber);
        if (order == null) throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        List<OrderDetailItemResponse> items = orderDao.findItemsByOrderId(order.getOrderId()).stream()
                .map(item -> OrderDetailItemResponse.from(
                        item,
                        productImageService.resolveImageUrl(item.getImageKey())
                ))
                .toList();
        Delivery delivery = deliveryDao.findByOrderId(order.getOrderId());
        OrderCancellation cancellation = cancellationDao.findLatestByOrder(order.getOrderId());
        String paymentStatus = orderDao.findLatestPaymentStatusByOrderId(order.getOrderId());
        String unavailableReason = cancelUnavailableReason(order.getOrderStatus(), paymentStatus,
                delivery == null ? null : delivery.getDeliveryStatus(),
                cancellation == null ? null : cancellation.getCancellationStatus());
        return new OrderDetailResponse(
                order.getOrderId(),
                order.getOrderNumber(),
                order.getOrderType(),
                order.getOrderStatus(),
                items,
                order.getTotalProductAmount(),
                order.getShippingFee(),
                order.getTotalAmount(),
                order.getRecipientName(),
                order.getRecipientPhone(),
                order.getPostalCode(),
                order.getAddress(),
                order.getAddressDetail(),
                order.getDeliveryRequest(),
                OrderUtcTime.fromDatabaseUtc(order.getPaymentExpiresAt()),
                OrderUtcTime.fromDatabaseUtc(order.getCreatedAt()),
                OrderUtcTime.fromDatabaseUtc(order.getPaidAt()),
                orderDao.findSuccessfulPaymentMethodByOrderId(order.getOrderId()),
                orderDao.findLatestPaymentStatusByOrderId(order.getOrderId()),
                delivery == null ? null : delivery.getDeliveryStatus(),
                delivery == null ? null : delivery.getCarrier(),
                delivery == null ? null : delivery.getTrackingNumber(),
                delivery == null ? null : OrderUtcTime.fromDatabaseUtc(delivery.getShippedAt()),
                delivery == null ? null : OrderUtcTime.fromDatabaseUtc(delivery.getDeliveredAt()),
                unavailableReason == null,
                cancellation == null ? null : cancellation.getCancellationStatus(),
                cancellation == null ? null : OrderUtcTime.fromDatabaseUtc(cancellation.getCompletedAt()),
                cancellation == null ? null : cancellation.getCancelAmount(),
                cancellation == null ? null : cancellation.getCancellationReason(),
                unavailableReason
        );
    }

    @Override
    @Transactional(readOnly = true)
    public OrderStatusResponse getStatus(Long memberId, String orderNumber) {
        requireMember(memberId);
        requireOrderNumber(orderNumber);
        OrderStatusRow order = orderDao.findStatusByMemberAndOrderNumber(memberId, orderNumber);
        if (order == null) throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        return new OrderStatusResponse(
                order.getOrderNumber(),
                order.getOrderStatus(),
                order.getTotalAmount(),
                OrderUtcTime.fromDatabaseUtc(order.getPaymentExpiresAt()),
                OrderUtcTime.fromDatabaseUtc(order.getPaidAt())
        );
    }

    @Override
    @Transactional(readOnly = true)
    public OrderHistoryResponse listOrders(Long memberId, int page, int size, String status,
                                           LocalDate startDate, LocalDate endDate) {
        requireMember(memberId);
        if (page < 1 || size < 1 || size > 50 || (startDate != null && endDate != null && startDate.isAfter(endDate))) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }

        String orderStatus = null;
        String deliveryStatus = null;
        if (status != null && !status.isBlank()) {
            try {
                OrderStatus parsed = OrderStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
                if (Set.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED).contains(parsed)) {
                    deliveryStatus = DeliveryStatus.valueOf(parsed.name()).name();
                } else {
                    orderStatus = parsed.name();
                }
            } catch (IllegalArgumentException exception) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
        }

        ZoneId seoul = ZoneId.of("Asia/Seoul");
        LocalDateTime startInclusive = startDate == null ? null
                : LocalDateTime.ofInstant(startDate.atStartOfDay(seoul).toInstant(), ZoneOffset.UTC);
        LocalDateTime endExclusive = endDate == null ? null
                : LocalDateTime.ofInstant(endDate.plusDays(1).atStartOfDay(seoul).toInstant(), ZoneOffset.UTC);
        long offset = (long) (page - 1) * size;
        long total = orderDao.countHistory(memberId, orderStatus, deliveryStatus, startInclusive, endExclusive);
        List<OrderHistoryRow> rows = orderDao.findHistoryPage(
                memberId, offset, size, orderStatus, deliveryStatus, startInclusive, endExclusive
        );

        Map<Long, List<OrderHistoryItemView>> itemsByOrder = new HashMap<>();
        if (!rows.isEmpty()) {
            List<Long> orderIds = rows.stream().map(OrderHistoryRow::getOrderId).toList();
            for (OrderHistoryItemView item : orderDao.findHistoryItemsByOrderIds(orderIds)) {
                itemsByOrder.computeIfAbsent(item.getOrderId(), ignored -> new ArrayList<>()).add(item);
            }
        }
        List<OrderHistoryEntry> items = rows.stream().map(row -> {
            List<OrderHistoryItem> orderItems = itemsByOrder.getOrDefault(row.getOrderId(), List.of()).stream()
                    .map(item -> new OrderHistoryItem(
                            item.getProductId(), item.getProductName(), productImageService.resolveImageUrl(item.getImageKey()),
                            item.getColor(), item.getSize(), item.getQuantity(), item.getUnitPrice(), item.getTotalPrice()
                    )).toList();
            return new OrderHistoryEntry(
                    row.getOrderNumber(), row.getOrderType(), row.getOrderStatus(), row.getTotalProductAmount(),
                    row.getShippingFee(), row.getTotalAmount(), orderItems.size(),
                    orderItems.stream().mapToLong(item -> item.quantity() == null ? 0 : item.quantity()).sum(),
                    OrderUtcTime.fromDatabaseUtc(row.getCreatedAt()), OrderUtcTime.fromDatabaseUtc(row.getPaidAt()),
                    OrderUtcTime.fromDatabaseUtc(row.getPaymentExpiresAt()), row.getDeliveryStatus(), orderItems,
                    cancelUnavailableReason(row.getOrderStatus(), row.getPaymentStatus(), row.getDeliveryStatus(),
                            row.getCancellationStatus()) == null,
                    row.getCancellationStatus(), OrderUtcTime.fromDatabaseUtc(row.getCanceledAt()),
                    row.getCancelAmount(), row.getCancelReason(),
                    cancelUnavailableReason(row.getOrderStatus(), row.getPaymentStatus(), row.getDeliveryStatus(),
                            row.getCancellationStatus())
            );
        }).toList();
        int totalPages = total == 0 ? 0 : (int) ((total + size - 1) / size);
        return new OrderHistoryResponse(items, page, size, total, totalPages, page < totalPages);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderDeliveryResponse getDelivery(Long memberId, String orderNumber) {
        requireMember(memberId);
        requireOrderNumber(orderNumber);
        OrderHeader order = orderDao.findByMemberAndOrderNumber(memberId, orderNumber);
        if (order == null) throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        Delivery delivery = deliveryDao.findByOrderId(order.getOrderId());
        if (delivery == null) throw new BusinessException(OrderErrorCode.DELIVERY_NOT_FOUND);
        return new OrderDeliveryResponse(order.getOrderNumber(), order.getOrderStatus(), delivery.getDeliveryStatus(),
                delivery.getCarrier(), delivery.getTrackingNumber(),
                OrderUtcTime.fromDatabaseUtc(delivery.getShippedAt()),
                OrderUtcTime.fromDatabaseUtc(delivery.getDeliveredAt()));
    }

    private List<OrderLine> previewCart(Long memberId, List<Long> cartItemIds) {
        List<OrderPreviewCandidate> candidates = orderDao.findPreviewByCartItemIds(memberId, cartItemIds);
        if (candidates.size() != cartItemIds.size()) {
            throw new BusinessException(OrderErrorCode.ORDER_CART_ITEM_NOT_FOUND);
        }
        Map<Long, OrderPreviewCandidate> byId = new HashMap<>();
        candidates.forEach(candidate -> byId.put(candidate.getCartItemId(), candidate));
        List<OrderLine> lines = new ArrayList<>(cartItemIds.size());
        for (Long cartItemId : cartItemIds) {
            OrderPreviewCandidate candidate = byId.get(cartItemId);
            if (candidate == null) throw new BusinessException(OrderErrorCode.ORDER_CART_ITEM_NOT_FOUND);
            lines.add(toLine(candidate, candidate.getCartItemId(), candidate.getQuantity()));
        }
        return lines;
    }

    private List<OrderLine> previewDirect(List<OrderItemRequest> requests) {
        List<Long> ids = requests.stream().map(OrderItemRequest::productOptionId).toList();
        Map<Long, OrderPreviewCandidate> candidates = new HashMap<>();
        orderDao.findPreviewByProductOptionIds(ids)
                .forEach(candidate -> candidates.put(candidate.getProductOptionId(), candidate));
        List<OrderLine> lines = new ArrayList<>(requests.size());
        for (OrderItemRequest item : requests) {
            OrderPreviewCandidate candidate = candidates.get(item.productOptionId());
            if (candidate == null) throw new BusinessException(CartErrorCode.PRODUCT_OPTION_NOT_FOUND);
            lines.add(toLine(candidate, null, item.quantity()));
        }
        return lines;
    }

    private List<OrderCartLine> readSelectedCartLines(Long memberId, List<Long> requestedIds) {
        List<OrderCartLine> rows = orderDao.findCartLinesByMemberAndIds(memberId, requestedIds);
        if (rows.size() != requestedIds.size()) {
            throw new BusinessException(OrderErrorCode.ORDER_CART_ITEM_NOT_FOUND);
        }
        return rows;
    }

    private List<OrderLine> lockAndBuildCurrentLines(
            OrderCreateRequest request,
            List<OrderCartLine> cartSnapshot
    ) {
        TreeSet<Long> optionIds = new TreeSet<>();
        if (request.orderType() == OrderType.CART) {
            cartSnapshot.forEach(line -> optionIds.add(line.getProductOptionId()));
        } else {
            request.items().forEach(item -> optionIds.add(item.productOptionId()));
        }

        Map<Long, OrderProductOption> options = new TreeMap<>();
        for (Long optionId : optionIds) {
            OrderProductOption option = orderDao.findProductOptionForUpdate(optionId);
            if (option == null) throw new BusinessException(CartErrorCode.PRODUCT_OPTION_NOT_FOUND);
            options.put(optionId, option);
        }

        TreeSet<Long> productIds = new TreeSet<>();
        options.values().forEach(option -> productIds.add(option.getProductId()));
        Map<Long, OrderProduct> products = new TreeMap<>();
        for (Long productId : productIds) {
            OrderProduct product = orderDao.findProductForUpdate(productId);
            if (product == null) throw new BusinessException(CartErrorCode.PRODUCT_OPTION_NOT_FOUND);
            products.put(productId, product);
        }

        Map<Long, OrderCartLine> lockedCartLines = new HashMap<>();
        if (request.orderType() == OrderType.CART) {
            for (OrderCartLine snapshot : cartSnapshot) {
                OrderCartLine locked = orderDao.findCartLineForUpdate(
                        snapshot.getMemberId(), snapshot.getCartItemId()
                );
                if (locked == null || !locked.getProductOptionId().equals(snapshot.getProductOptionId())) {
                    throw new BusinessException(OrderErrorCode.ORDER_CART_ITEM_NOT_FOUND);
                }
                lockedCartLines.put(locked.getCartItemId(), locked);
            }
        }

        Map<Long, String> images = new HashMap<>();
        for (OrderProductImage image : orderDao.findPrimaryImagesByProductIds(new ArrayList<>(productIds))) {
            images.put(image.getProductId(), image.getImageKey());
        }

        List<OrderLine> lines = new ArrayList<>();
        if (request.orderType() == OrderType.CART) {
            for (Long cartItemId : request.cartItemIds()) {
                OrderCartLine cartLine = lockedCartLines.get(cartItemId);
                if (cartLine == null) throw new BusinessException(OrderErrorCode.ORDER_CART_ITEM_NOT_FOUND);
                OrderProductOption option = options.get(cartLine.getProductOptionId());
                OrderProduct product = products.get(option.getProductId());
                lines.add(toLine(option, product, images.get(product.getProductId()),
                        cartLine.getCartItemId(), cartLine.getQuantity()));
            }
        } else {
            for (OrderItemRequest item : request.items()) {
                OrderProductOption option = options.get(item.productOptionId());
                OrderProduct product = products.get(option.getProductId());
                lines.add(toLine(option, product, images.get(product.getProductId()), null, item.quantity()));
            }
        }
        return lines;
    }

    private OrderLine toLine(OrderPreviewCandidate candidate, Long cartItemId, Integer quantity) {
        requireAvailable(candidate.getProductStatus(), candidate.getActive(), candidate.getStockQuantity(), quantity);
        return line(candidate.getProductId(), candidate.getProductOptionId(), candidate.getProductName(),
                candidate.getImageKey(), candidate.getColor(), candidate.getSize(),
                candidate.getPrice(), cartItemId, quantity);
    }

    private OrderLine toLine(
            OrderProductOption option,
            OrderProduct product,
            String imageKey,
            Long cartItemId,
            Integer quantity
    ) {
        requireAvailable(product.getProductStatus(), option.getActive(), option.getStockQuantity(), quantity);
        return line(product.getProductId(), option.getProductOptionId(), product.getProductName(), imageKey,
                option.getColor(), option.getSize(), product.getPrice(), cartItemId, quantity);
    }

    private OrderLine line(
            Long productId,
            Long productOptionId,
            String productName,
            String imageKey,
            String color,
            String size,
            Integer price,
            Long cartItemId,
            Integer quantity
    ) {
        int totalPrice = pricingPolicy.itemTotal(price, quantity);
        return new OrderLine(cartItemId, productId, productOptionId, productName, imageKey,
                color, size, price, quantity, totalPrice);
    }

    private void requireAvailable(String productStatus, Boolean active, Integer stock, Integer quantity) {
        if (!"ON_SALE".equals(productStatus)) throw new BusinessException(CartErrorCode.PRODUCT_NOT_ON_SALE);
        if (!Boolean.TRUE.equals(active)) throw new BusinessException(CartErrorCode.PRODUCT_OPTION_INACTIVE);
        if (stock == null || stock <= 0) throw new BusinessException(CartErrorCode.PRODUCT_OUT_OF_STOCK);
        if (quantity == null || quantity <= 0) throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        if (quantity > stock) throw new BusinessException(CartErrorCode.INSUFFICIENT_STOCK);
    }

    private void validateCreateRequest(OrderCreateRequest request) {
        if (request == null || request.orderRequestId() == null
                || request.addressId() == null || request.addressId() <= 0
                || request.expectedTotalAmount() == null || request.expectedTotalAmount() < 0
                || !OrderRequestRules.validSelection(request.orderType(), request.cartItemIds(), request.items())) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        try {
            UUID.fromString(request.orderRequestId());
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        if (request.deliveryRequest() != null && request.deliveryRequest().trim().length() > 255) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }

    private void requireValidSelection(OrderType type, List<Long> cartIds, List<OrderItemRequest> items) {
        if (!OrderRequestRules.validSelection(type, cartIds, items)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }

    private OrderCreateResponse toCreateResponse(OrderHeader order) {
        return new OrderCreateResponse(
                order.getOrderId(),
                order.getOrderNumber(),
                order.getOrderStatus(),
                order.getTotalProductAmount(),
                order.getShippingFee(),
                order.getTotalAmount(),
                OrderUtcTime.fromDatabaseUtc(order.getPaymentExpiresAt()),
                OrderUtcTime.fromDatabaseUtc(order.getCreatedAt())
        );
    }

    private String normalizeDeliveryRequest(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        if (normalized.length() > 255) throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        return normalized;
    }

    private String cancelUnavailableReason(OrderStatus orderStatus, String paymentStatus,
                                           DeliveryStatus deliveryStatus, CancellationStatus cancellationStatus) {
        if (cancellationStatus == CancellationStatus.PROCESSING || cancellationStatus == CancellationStatus.UNKNOWN) {
            return "취소 결과를 확인하고 있습니다.";
        }
        if (orderStatus == OrderStatus.PENDING_PAYMENT) return null;
        if (orderStatus == OrderStatus.PAID && "DONE".equals(paymentStatus)
                && deliveryStatus == DeliveryStatus.PREPARING) return null;
        if (orderStatus == OrderStatus.CANCEL_PENDING) return "취소 결과를 확인하고 있습니다.";
        if (orderStatus == OrderStatus.CANCELED) return "이미 취소된 주문입니다.";
        if (deliveryStatus == DeliveryStatus.SHIPPING || deliveryStatus == DeliveryStatus.DELIVERED
                || deliveryStatus == DeliveryStatus.CANCELED) return "배송이 시작되었거나 취소가 완료된 주문입니다.";
        if (orderStatus == OrderStatus.PAYMENT_PROCESSING) return "결제 결과 확인 중에는 주문을 취소할 수 없습니다.";
        return "현재 주문 상태에서는 취소할 수 없습니다.";
    }

    private void requireMember(Long memberId) {
        if (memberId == null || memberId <= 0) throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }

    private void requireOrderNumber(String orderNumber) {
        if (orderNumber == null || orderNumber.isBlank() || orderNumber.length() > 64) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }
}
