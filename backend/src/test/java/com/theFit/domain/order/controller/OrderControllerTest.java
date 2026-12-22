package com.theFit.domain.order.controller;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderCancelRequest;
import com.theFit.domain.order.model.dto.OrderCancellationResponse;
import com.theFit.domain.order.model.dto.CancellationStatus;
import com.theFit.domain.order.model.dto.OrderCreateResponse;
import com.theFit.domain.order.model.dto.OrderCreateResult;
import com.theFit.domain.order.model.dto.OrderDetailResponse;
import com.theFit.domain.order.model.dto.OrderDetailItemResponse;
import com.theFit.domain.order.model.dto.OrderDeliveryResponse;
import com.theFit.domain.order.model.dto.OrderHistoryResponse;
import com.theFit.domain.order.model.dto.DeliveryStatus;
import com.theFit.domain.order.model.dto.OrderPreviewRequest;
import com.theFit.domain.order.model.dto.OrderPreviewResponse;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.order.model.dto.OrderStatusResponse;
import com.theFit.domain.order.model.service.OrderService;
import com.theFit.domain.order.model.service.OrderCancellationService;
import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.security.AccessTokenStore;
import com.theFit.global.security.JwtTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class OrderControllerTest {

    private static final Long MEMBER_ID = 42L;
    private static final String ORDER_NUMBER = "TF-681ad07b11e34f2ba53d2d8543a5eaaa";
    private static final Instant CREATED_AT = Instant.parse("2026-12-22T05:11:17Z");
    private static final Instant EXPIRES_AT = Instant.parse("2026-12-22T05:21:17Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private OrderCancellationService orderCancellationService;

    @MockitoBean
    private AccessTokenStore accessTokenStore;

    @MockitoBean
    private MemberDao memberDao;

    @Test
    @DisplayName("미인증 주문 요청은 401")
    void unauthenticatedOrderRequestIsRejected() throws Exception {
        mockMvc.perform(post("/api/orders/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderType\":\"DIRECT\",\"items\":[{\"productOptionId\":1,\"quantity\":1}]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/orders/{orderNumber}/delivery", ORDER_NUMBER))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/orders/{orderNumber}/cancel", ORDER_NUMBER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cancellationRequestId\":\"a4a0d74c-0b8d-4a72-98f3-087b0686b584\",\"cancelReason\":\"단순 변심\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(orderService, orderCancellationService);
    }

    @Test
    @DisplayName("주문 취소 완료는 200, 취소 결과 확인 중은 202로 반환")
    void cancellationEndpointDistinguishesCompletedAndPending() throws Exception {
        String token = authenticatedToken();
        var completed = new OrderCancellationResponse(ORDER_NUMBER, OrderStatus.CANCELED,
                CancellationStatus.COMPLETED, 0, "단순 변심", CREATED_AT, CREATED_AT, "주문이 취소되었습니다.");
        var pending = new OrderCancellationResponse(ORDER_NUMBER, OrderStatus.CANCEL_PENDING,
                CancellationStatus.UNKNOWN, 64000, "단순 변심", CREATED_AT, null, "취소 결과를 확인하고 있습니다.");
        when(orderCancellationService.cancel(eq(MEMBER_ID), eq(ORDER_NUMBER), any(OrderCancelRequest.class)))
                .thenReturn(completed).thenReturn(pending);
        when(orderCancellationService.getCancellation(MEMBER_ID, ORDER_NUMBER)).thenReturn(pending);
        String body = "{\"cancellationRequestId\":\"a4a0d74c-0b8d-4a72-98f3-087b0686b584\",\"cancelReason\":\"단순 변심\"}";

        mockMvc.perform(post("/api/orders/{orderNumber}/cancel", ORDER_NUMBER)
                        .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellationStatus").value("COMPLETED"));
        mockMvc.perform(post("/api/orders/{orderNumber}/cancel", ORDER_NUMBER)
                        .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.orderStatus").value("CANCEL_PENDING"));
        mockMvc.perform(get("/api/orders/{orderNumber}/cancellation", ORDER_NUMBER)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellationStatus").value("UNKNOWN"));
    }

    @Test
    @DisplayName("JWT 주문서 미리보기와 주문 생성, 상세 및 경량 상태 조회")
    void jwtMemberCanUseAllOrderEndpoints() throws Exception {
        String token = authenticatedToken();
        when(orderService.preview(eq(MEMBER_ID), any(OrderPreviewRequest.class)))
                .thenReturn(new OrderPreviewResponse(List.of(), 0, 0, 0, null));
        when(orderService.create(eq(MEMBER_ID), any(OrderCreateRequest.class)))
                .thenReturn(new OrderCreateResult(createResponse(), false))
                .thenReturn(new OrderCreateResult(createResponse(), true));
        when(orderService.getOrder(MEMBER_ID, ORDER_NUMBER)).thenReturn(new OrderDetailResponse(
                1L, ORDER_NUMBER, com.theFit.domain.order.model.dto.OrderType.DIRECT,
                OrderStatus.PENDING_PAYMENT,
                List.of(new OrderDetailItemResponse(1L, 1L, 256L, null, "셔츠", null,
                        "DEFAULT", "M", 64000, 1, 64000, CREATED_AT)),
                64000, 0, 64000,
                "홍길동", "01012345678", "01234", "서울 주소", "101호", null,
                EXPIRES_AT, CREATED_AT, null, null, null, null, null, null, null, null
        ));
        when(orderService.getStatus(MEMBER_ID, ORDER_NUMBER)).thenReturn(new OrderStatusResponse(
                ORDER_NUMBER, OrderStatus.PENDING_PAYMENT, 64000,
                EXPIRES_AT, null
        ));
        String orderRequestId = "a4a0d74c-0b8d-4a72-98f3-087b0686b584";
        when(orderService.getByRequestId(MEMBER_ID, orderRequestId)).thenReturn(createResponse());

        mockMvc.perform(post("/api/orders/preview")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderType\":\"DIRECT\",\"items\":[{\"productOptionId\":256,\"quantity\":1}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(0));

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.orderNumber").value(ORDER_NUMBER))
                .andExpect(jsonPath("$.data.orderStatus").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-22T05:11:17Z"))
                .andExpect(jsonPath("$.data.paymentExpiresAt").value("2026-12-22T05:21:17Z"));

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderNumber").value(ORDER_NUMBER));

        mockMvc.perform(get("/api/orders/" + ORDER_NUMBER)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.address").value("서울 주소"))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-22T05:11:17Z"))
                .andExpect(jsonPath("$.data.paymentExpiresAt").value("2026-12-22T05:21:17Z"))
                .andExpect(jsonPath("$.data.paidAt").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.paymentMethod").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.items[0].createdAt").value("2026-12-22T05:11:17Z"));

        mockMvc.perform(get("/api/orders/" + ORDER_NUMBER + "/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(64000))
                .andExpect(jsonPath("$.data.paymentExpiresAt").value("2026-12-22T05:21:17Z"))
                .andExpect(jsonPath("$.data.paidAt").value(org.hamcrest.Matchers.nullValue()));

        mockMvc.perform(get("/api/orders/requests/" + orderRequestId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderNumber").value(ORDER_NUMBER))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-22T05:11:17Z"));

        verify(orderService).preview(eq(MEMBER_ID), any(OrderPreviewRequest.class));
        verify(orderService, times(2)).create(eq(MEMBER_ID), any(OrderCreateRequest.class));
        verify(orderService).getOrder(MEMBER_ID, ORDER_NUMBER);
        verify(orderService).getStatus(MEMBER_ID, ORDER_NUMBER);
        verify(orderService).getByRequestId(MEMBER_ID, orderRequestId);
    }

    @Test
    @DisplayName("회원 주문내역과 배송현황 조회는 로그인 회원 범위로 반환")
    void listAndDeliveryEndpointsRequireAuthenticatedMember() throws Exception {
        String token = authenticatedToken();
        when(orderService.listOrders(eq(MEMBER_ID), eq(1), eq(10), eq("PAID"), isNull(), isNull()))
                .thenReturn(new OrderHistoryResponse(List.of(), 1, 10, 0, 0, false));
        when(orderService.getDelivery(MEMBER_ID, ORDER_NUMBER)).thenReturn(new OrderDeliveryResponse(
                ORDER_NUMBER, OrderStatus.PAID, DeliveryStatus.PREPARING, null, null, null, null
        ));
        when(orderService.listOrders(eq(MEMBER_ID), eq(0), eq(10), isNull(), isNull(), isNull()))
                .thenThrow(new BusinessException(com.theFit.global.exception.CommonErrorCode.INVALID_INPUT));

        mockMvc.perform(get("/api/orders?page=1&size=10&status=PAID")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.items").isArray());
        mockMvc.perform(get("/api/orders/{orderNumber}/delivery", ORDER_NUMBER)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deliveryStatus").value("PREPARING"));
        verify(orderService).listOrders(MEMBER_ID, 1, 10, "PAID", null, null);

        mockMvc.perform(get("/api/orders?page=0")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("주문 요청 ID 조회는 UUID 형식만 허용하고 비회원은 차단")
    void requestIdLookupValidatesUuidAndRequiresAuthentication() throws Exception {
        String validId = "a4a0d74c-0b8d-4a72-98f3-087b0686b584";
        mockMvc.perform(get("/api/orders/requests/not-a-uuid")
                        .header("Authorization", "Bearer " + authenticatedToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        mockMvc.perform(get("/api/orders/requests/" + validId))
                .andExpect(status().isUnauthorized());
        when(orderService.getByRequestId(MEMBER_ID, validId))
                .thenThrow(new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        mockMvc.perform(get("/api/orders/requests/" + validId)
                        .header("Authorization", "Bearer " + authenticatedToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("ORDER_NOT_FOUND"));
        verify(orderService, times(1)).getByRequestId(MEMBER_ID, validId);
    }

    @Test
    @DisplayName("중복 옵션과 잘못된 주문 입력은 서비스 호출 전 400")
    void invalidOrderSelectionIsRejected() throws Exception {
        mockMvc.perform(post("/api/orders/preview")
                        .header("Authorization", "Bearer " + authenticatedToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderType\":\"DIRECT\",\"items\":[{" +
                                "\"productOptionId\":256,\"quantity\":1},{\"productOptionId\":256,\"quantity\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("Swagger에는 주문 및 배송 조회 API와 JWT 보안 설정이 기록")
    void swaggerDocumentsOrderEndpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/orders/preview'].post.summary").value("주문서 미리보기"))
                .andExpect(jsonPath("$.paths['/api/orders'].post.summary").value("주문 생성 및 재고 확보"))
                .andExpect(jsonPath("$.paths['/api/orders'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/orders/{orderNumber}'].get.summary").value("주문 상세 조회"))
                .andExpect(jsonPath("$.paths['/api/orders'].get.summary").value("주문내역 목록 조회"))
                .andExpect(jsonPath("$.paths['/api/orders/{orderNumber}/delivery'].get.summary").value("주문 배송현황 조회"))
                .andExpect(jsonPath("$.paths['/api/orders/{orderNumber}/status'].get.summary").value("주문 상태 조회"))
                .andExpect(jsonPath("$.paths['/api/orders/requests/{orderRequestId}'].get.summary")
                        .value("요청 식별자로 주문 조회"));
    }

    private String authenticatedToken() {
        Jwt jwt = jwtTokenService.issueAccessToken(MEMBER_ID);
        when(accessTokenStore.isActive(jwt.getId(), MEMBER_ID)).thenReturn(true);
        Member member = new Member();
        member.setMemberId(MEMBER_ID);
        member.setRole("USER");
        member.setStatus("ACTIVE");
        when(memberDao.findById(MEMBER_ID)).thenReturn(member);
        return jwt.getTokenValue();
    }

    private static OrderCreateResponse createResponse() {
        return new OrderCreateResponse(
                1L, ORDER_NUMBER, OrderStatus.PENDING_PAYMENT, 64000, 0, 64000,
                EXPIRES_AT, CREATED_AT
        );
    }

    private static String createBody() {
        return """
                {"orderRequestId":"a4a0d74c-0b8d-4a72-98f3-087b0686b584","orderType":"DIRECT","items":[{"productOptionId":256,"quantity":1}],"addressId":1,"expectedTotalAmount":64000}
                """;
    }
}
