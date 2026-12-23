package com.theFit.domain.order.controller;

import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderCreateResponse;
import com.theFit.domain.order.model.dto.OrderCreateResult;
import com.theFit.domain.order.model.dto.OrderCancelRequest;
import com.theFit.domain.order.model.dto.OrderCancellationResponse;
import com.theFit.domain.order.model.dto.OrderDetailResponse;
import com.theFit.domain.order.model.dto.OrderDeliveryResponse;
import com.theFit.domain.order.model.dto.OrderHistoryResponse;
import com.theFit.domain.order.model.dto.OrderPreviewRequest;
import com.theFit.domain.order.model.dto.OrderPreviewResponse;
import com.theFit.domain.order.model.dto.OrderStatusResponse;
import com.theFit.domain.order.model.service.OrderService;
import com.theFit.domain.order.model.service.OrderCancellationService;
import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dto.CancellationStatus;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.regex.Pattern;
import java.time.LocalDate;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/orders")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Order", description = "회원 주문 미리보기, 생성 및 조회 API")
public class OrderController {

    private static final Pattern ORDER_REQUEST_ID_PATTERN = Pattern.compile(
            "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"
    );

    private final OrderService orderService;
    private final OrderCancellationService orderCancellationService;

    @PostMapping("/{orderNumber}/cancel")
    @Operation(summary = "주문 전체 취소", description = "배송 시작 전 본인 주문을 취소합니다. PENDING_PAYMENT는 토스 호출 없이 취소하고 옵션 재고를 복구합니다. PAID 주문은 결제 승인 금액 전액을 토스에 취소 요청하며 외부 결과가 불명확하면 CANCEL_PENDING 상태에서 대사합니다. 같은 UUID 재요청은 기존 결과를 반환하고 같은 UUID의 다른 사유는 409입니다.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json", examples = @ExampleObject(value = "{\"cancellationRequestId\":\"a4a0d74c-0b8d-4a72-98f3-087b0686b584\",\"cancelReason\":\"단순 변심\"}")))
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "미결제 취소 완료, 결제 취소 완료 또는 동일 요청 결과 재생"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "토스 취소 결과 확인 중. 재고는 아직 복구하지 않습니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 UUID 또는 취소 사유"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 주문이 아님 또는 주문 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "취소 불가 상태, 배송 시작, 금액 불일치 또는 요청 UUID 충돌")
    })
    public ResponseEntity<ApiResponse<OrderCancellationResponse>> cancelOrder(
            @AuthenticationPrincipal Long memberId,
            @NotBlank @Size(max = 64) @PathVariable String orderNumber,
            @Valid @RequestBody OrderCancelRequest request
    ) {
        OrderCancellationResponse response = orderCancellationService.cancel(memberId, orderNumber, request);
        if (response.cancellationStatus() == CancellationStatus.FAILED) {
            throw new BusinessException(OrderErrorCode.ORDER_CANCELLATION_NOT_ALLOWED);
        }
        HttpStatus status = response.cancellationStatus() == CancellationStatus.PROCESSING
                || response.cancellationStatus() == CancellationStatus.UNKNOWN ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(ApiResponse.success(response));
    }

    @GetMapping("/{orderNumber}/cancellation")
    @Operation(summary = "주문 취소 상태 조회", description = "본인 주문의 최신 취소 요청 상태와 정제된 안내를 조회합니다. 결제 키와 내부 멱등키는 반환하지 않습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "최신 취소 상태"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 주문 또는 취소 요청 없음")
    })
    public ResponseEntity<ApiResponse<OrderCancellationResponse>> getCancellation(
            @AuthenticationPrincipal Long memberId,
            @NotBlank @Size(max = 64) @PathVariable String orderNumber
    ) {
        return ResponseEntity.ok(ApiResponse.success(orderCancellationService.getCancellation(memberId, orderNumber)));
    }

    @GetMapping
    @Operation(summary = "주문내역 목록 조회", description = "로그인 회원의 주문을 최신순으로 페이지 조회합니다. 기본 페이지 1, 크기 10(최대 50)이며 기본 목록에서는 결제 실패·만료 주문을 제외하고 status로 명시해 조회할 수 있습니다. status에는 주문 상태 또는 PREPARING/SHIPPING/DELIVERED 배송 상태를 전달합니다. startDate/endDate는 한국 시간 기준 날짜이며 양 끝 날짜를 포함합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "주문내역 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"success":true,"data":{"items":[{"orderNumber":"TF-681ad07b11e34f2ba53d2d8543a5eaaa","orderType":"CART","orderStatus":"PAID","totalProductAmount":421040,"shippingFee":0,"totalAmount":421040,"itemCount":4,"totalQuantity":4,"createdAt":"2026-12-22T05:35:00Z","paidAt":"2026-12-22T05:36:26Z","paymentExpiresAt":"2026-12-22T05:45:00Z","deliveryStatus":"PREPARING","items":[{"productId":1,"productName":"상품명","imageUrl":"https://example.com/item.jpg","color":"DEFAULT","size":"M","quantity":1,"unitPrice":64800,"totalPrice":64800}]}],"page":1,"size":10,"totalElements":20,"totalPages":2,"hasNext":true},"error":null}
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "페이지, 상태 또는 날짜 범위가 잘못됨"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 만료된 JWT")
    })
    public ResponseEntity<ApiResponse<OrderHistoryResponse>> listOrders(
            @AuthenticationPrincipal Long memberId,
            @Parameter(description = "1부터 시작하는 페이지 번호", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "페이지 크기 (1~50)", example = "10")
            @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "OrderStatus 또는 PREPARING/SHIPPING/DELIVERED 배송 상태", example = "PAID")
            @RequestParam(required = false) String status,
            @Parameter(description = "조회 시작일, 한국 시간 기준 yyyy-MM-dd", example = "2026-11-01")
            @RequestParam(required = false) LocalDate startDate,
            @Parameter(description = "조회 종료일, 한국 시간 기준 yyyy-MM-dd", example = "2026-12-31")
            @RequestParam(required = false) LocalDate endDate
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                orderService.listOrders(memberId, page, size, status, startDate, endDate)
        ));
    }

    @PostMapping("/preview")
    @Operation(
            summary = "주문서 미리보기",
            description = "CART 또는 DIRECT 주문의 현재 가격과 옵션 재고를 확인합니다. 주문 생성, 재고 차감, 장바구니 변경은 하지 않습니다. 기본 배송지가 없어도 미리보기를 반환합니다. 항목은 최대 50개입니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = "application/json", examples = {
                            @ExampleObject(name = "장바구니 주문", value = "{\"orderType\":\"CART\",\"cartItemIds\":[1,2] }"),
                            @ExampleObject(name = "바로 구매", value = "{\"orderType\":\"DIRECT\",\"items\":[{\"productOptionId\":256,\"quantity\":1}]}")
                    })
            )
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "현재 가격, 수량, 배송비 및 기본 배송지 미리보기",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"success":true,"data":{"items":[{"productId":1,"productOptionId":256,"cartItemId":1,"productName":"오버핏 셔츠","imageUrl":"https://example.com/shirt.jpg","color":"DEFAULT","size":"M","unitPrice":64800,"quantity":2,"totalPrice":129600}],"totalProductAmount":129600,"shippingFee":0,"totalAmount":129600,"defaultAddress":{"addressId":1,"addressName":"집","recipientName":"홍길동","recipientPhone":"01012345678","postalCode":"06236","address":"서울특별시 강남구 테헤란로 123","addressDetail":"101동 1001호","isDefault":true}},"error":null}
                            """))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 주문 유형, 비어 있거나 중복된 항목, 50개 초과 또는 잘못된 수량"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 만료된 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 장바구니 항목 또는 상품 옵션을 찾을 수 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "판매 중단, 옵션 비활성, 품절 또는 재고 부족")
    })
    public ResponseEntity<ApiResponse<OrderPreviewResponse>> preview(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody OrderPreviewRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(orderService.preview(memberId, request)));
    }

    @PostMapping
    @Operation(
            summary = "주문 생성 및 재고 확보",
            description = "현재 가격과 재고를 재검증한 뒤 재고를 선차감하고 주문과 상품·배송지 스냅샷을 저장합니다. 결제 대기 기본 만료는 10분입니다. 같은 회원이 같은 orderRequestId와 같은 요청 내용으로 재시도하면 기존 주문을 200으로 반환하고 재고를 추가 차감하지 않습니다. 요청 내용이 다르면 409입니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = "application/json", examples = {
                            @ExampleObject(name = "장바구니 주문", value = "{\"orderRequestId\":\"a4a0d74c-0b8d-4a72-98f3-087b0686b584\",\"orderType\":\"CART\",\"cartItemIds\":[1,2],\"addressId\":1,\"deliveryRequest\":\"문 앞에 놓아주세요\",\"expectedTotalAmount\":129600}"),
                            @ExampleObject(name = "바로 구매", value = "{\"orderRequestId\":\"b7d1e2f8-4fc0-4e6b-a4de-1ab2e19a8460\",\"orderType\":\"DIRECT\",\"items\":[{\"productOptionId\":256,\"quantity\":1}],\"addressId\":1,\"expectedTotalAmount\":64800}")
                    })
            )
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201",
                    description = "신규 주문 생성 성공. PENDING_PAYMENT 상태이며 옵션 재고를 확보했습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"success":true,"data":{"orderId":1,"orderNumber":"TF-681ad07b11e34f2ba53d2d8543a5eaaa","orderStatus":"PENDING_PAYMENT","totalProductAmount":129600,"shippingFee":0,"totalAmount":129600,"paymentExpiresAt":"2026-12-22T05:21:17Z","createdAt":"2026-12-22T05:11:17Z"},"error":null}
                            """))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "같은 멱등 요청의 기존 주문 반환. 재고는 추가 차감하지 않습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"success":true,"data":{"orderId":1,"orderNumber":"TF-681ad07b11e34f2ba53d2d8543a5eaaa","orderStatus":"PENDING_PAYMENT","totalProductAmount":129600,"shippingFee":0,"totalAmount":129600,"paymentExpiresAt":"2026-12-22T05:21:17Z","createdAt":"2026-12-22T05:11:17Z"},"error":null}
                            """))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 UUID, 주문 유형, 중복 항목, 수량 또는 요청 필드"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 만료된 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "주문할 옵션, 본인 장바구니 항목 또는 배송지를 찾을 수 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "재고 부족, 판매 불가, 금액 변경, 멱등 키 충돌 또는 금액 범위 초과")
    })
    public ResponseEntity<ApiResponse<OrderCreateResponse>> create(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody OrderCreateRequest request
    ) {
        OrderCreateResult result = orderService.create(memberId, request);
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(ApiResponse.success(result.order()));
    }

    @GetMapping("/requests/{orderRequestId}")
    @Operation(
            summary = "요청 식별자로 주문 조회",
            description = "주문 생성 결과를 받지 못한 경우 같은 회원의 orderRequestId로 기존 주문을 확인합니다. 조회만 수행하며 주문 생성이나 재고 변경은 하지 않습니다. 주문 생성 트랜잭션이 진행 중이면 아직 찾지 못할 수 있으므로 클라이언트는 제한된 횟수로 재조회해야 합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "요청 ID에 해당하는 본인 주문",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"success":true,"data":{"orderId":2,"orderNumber":"TF-681ad07b11e34f2ba53d2d8543a5eaaa","orderStatus":"PENDING_PAYMENT","totalProductAmount":198240,"shippingFee":0,"totalAmount":198240,"paymentExpiresAt":"2026-12-22T05:45:02Z","createdAt":"2026-12-22T05:35:02Z"},"error":null}
                            """))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "orderRequestId가 UUID 형식이 아님"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 만료된 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "해당 회원의 주문 요청을 찾을 수 없음")
    })
    public ResponseEntity<ApiResponse<OrderCreateResponse>> getByRequestId(
            @AuthenticationPrincipal Long memberId,
            @Parameter(description = "주문 생성 시 사용한 UUID 멱등 키", example = "a4a0d74c-0b8d-4a72-98f3-087b0686b584")
            @PathVariable String orderRequestId
    ) {
        if (orderRequestId == null || !ORDER_REQUEST_ID_PATTERN.matcher(orderRequestId).matches()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return ResponseEntity.ok(ApiResponse.success(orderService.getByRequestId(memberId, orderRequestId)));
    }

    @GetMapping("/{orderNumber}")
    @Operation(summary = "주문 상세 조회", description = "본인 주문의 주문 당시 상품·가격·옵션·배송지 스냅샷을 조회합니다. 저장된 상품 이미지 키는 현재 사용할 수 있는 URL로 변환합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "주문 상세 조회 성공",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"success":true,"data":{"orderId":1,"orderNumber":"TF-681ad07b11e34f2ba53d2d8543a5eaaa","orderType":"CART","orderStatus":"PAID","items":[{"orderItemId":1,"productId":1,"productOptionId":256,"productName":"오버핏 셔츠","imageUrl":"https://example.com/shirt.jpg","color":"DEFAULT","size":"M","unitPrice":64800,"quantity":2,"totalPrice":129600,"createdAt":"2026-12-22T05:11:17Z"}],"totalProductAmount":129600,"shippingFee":0,"totalAmount":129600,"recipientName":"홍길동","recipientPhone":"01012345678","postalCode":"06236","address":"서울특별시 강남구 테헤란로 123","addressDetail":"101동 1001호","deliveryRequest":"문 앞에 놓아주세요","paymentExpiresAt":"2026-12-22T05:21:17Z","createdAt":"2026-12-22T05:11:17Z","paidAt":"2026-12-22T05:12:00Z","paymentMethod":"카드","paymentStatus":"DONE","deliveryStatus":"PREPARING","carrier":null,"trackingNumber":null,"shippedAt":null,"deliveredAt":null},"error":null}
                            """))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 주문번호"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 만료된 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 주문이 아님 또는 주문번호 없음")
    })
    public ResponseEntity<ApiResponse<OrderDetailResponse>> getOrder(
            @AuthenticationPrincipal Long memberId,
            @Parameter(example = "TF-681ad07b11e34f2ba53d2d8543a5eaaa")
            @NotBlank @Size(max = 64) @PathVariable String orderNumber
    ) {
        return ResponseEntity.ok(ApiResponse.success(orderService.getOrder(memberId, orderNumber)));
    }

    @GetMapping("/{orderNumber}/delivery")
    @Operation(summary = "주문 배송현황 조회", description = "본인 주문의 배송 상태와 운송 정보를 조회합니다. 배송 정보가 아직 생성되지 않은 주문은 DELIVERY_NOT_FOUND를 반환합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "배송현황 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"success":true,"data":{"orderNumber":"TF-681ad07b11e34f2ba53d2d8543a5eaaa","orderStatus":"PAID","deliveryStatus":"SHIPPING","carrier":"택배사","trackingNumber":"1234567890","shippedAt":"2026-12-22T06:00:00Z","deliveredAt":null},"error":null}
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 만료된 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "주문이 없거나 본인 주문이 아님, 또는 배송 정보 미생성")
    })
    public ResponseEntity<ApiResponse<OrderDeliveryResponse>> getDelivery(
            @AuthenticationPrincipal Long memberId,
            @NotBlank @Size(max = 64) @PathVariable String orderNumber
    ) {
        return ResponseEntity.ok(ApiResponse.success(orderService.getDelivery(memberId, orderNumber)));
    }

    @GetMapping("/{orderNumber}/status")
    @Operation(summary = "주문 상태 조회", description = "QR 결제 확인 및 Polling용 경량 응답을 반환합니다. 상품 상세 목록은 조회하지 않습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "주문 상태 조회 성공",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"success":true,"data":{"orderNumber":"TF-681ad07b11e34f2ba53d2d8543a5eaaa","orderStatus":"PENDING_PAYMENT","totalAmount":129600,"paymentExpiresAt":"2026-12-22T05:21:17Z","paidAt":null},"error":null}
                            """))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 주문번호"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "미인증 또는 만료된 JWT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 주문이 아님 또는 주문번호 없음")
    })
    public ResponseEntity<ApiResponse<OrderStatusResponse>> getStatus(
            @AuthenticationPrincipal Long memberId,
            @Parameter(example = "TF-681ad07b11e34f2ba53d2d8543a5eaaa")
            @NotBlank @Size(max = 64) @PathVariable String orderNumber
    ) {
        return ResponseEntity.ok(ApiResponse.success(orderService.getStatus(memberId, orderNumber)));
    }
}
