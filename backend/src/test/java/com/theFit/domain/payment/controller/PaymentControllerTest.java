package com.theFit.domain.payment.controller;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.domain.payment.model.dto.PaymentMobileSessionResponse;
import com.theFit.domain.payment.model.dto.PaymentMobileResponse;
import com.theFit.domain.payment.model.dto.PaymentMobileItemResponse;
import com.theFit.domain.payment.model.dto.PaymentQrResponse;
import com.theFit.domain.payment.model.dto.PaymentConfirmRequest;
import com.theFit.domain.payment.model.dto.PaymentConfirmResponse;
import com.theFit.domain.payment.model.dto.PaymentStatus;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.payment.model.service.PaymentService;
import com.theFit.domain.payment.model.service.PaymentSessionService;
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
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "app.payment.public-base-url=http://localhost:5173",
        "app.payment.session-cookie-secure=false"
})
@AutoConfigureMockMvc
class PaymentControllerTest {
    private static final Long MEMBER_ID = 42L;

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenService jwtTokenService;
    @MockitoBean private PaymentService paymentService;
    @MockitoBean private PaymentSessionService sessionService;
    @MockitoBean private AccessTokenStore accessTokenStore;
    @MockitoBean private MemberDao memberDao;

    @Test
    @DisplayName("QR 발급은 JWT와 같은 출처 Origin이 필요")
    void qrIssuanceRequiresMemberJwt() throws Exception {
        mockMvc.perform(post("/api/payments/qr")
                        .header("Origin", "http://localhost:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"TF-1234567890abcdef\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(paymentService);
    }

    @Test
    @DisplayName("QR 교환은 JWT 없이 가능하지만 일회용 교환 결과를 HttpOnly 쿠키로 전달")
    void qrExchangeReturnsHttpOnlyPaymentCookie() throws Exception {
        String token = "random-token-value-123456789012345678901234567890";
        when(paymentService.exchangeQr(token))
                .thenReturn(new PaymentSessionService.IssuedMobileSession("opaque-session-id",
                        "TF-1234567890abcdef", Instant.now().plusSeconds(300)));
        when(sessionService.isCookieSecure()).thenReturn(false);

        mockMvc.perform(post("/api/payments/qr/exchange")
                        .header("Origin", "http://localhost:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("THEFIT_PAYMENT_SESSION=opaque-session-id"),
                        org.hamcrest.Matchers.containsString("HttpOnly"),
                        org.hamcrest.Matchers.containsString("SameSite=Lax"),
                        org.hamcrest.Matchers.containsString("Path=/api/payments"))))
                .andExpect(jsonPath("$.data.orderNumber").value("TF-1234567890abcdef"));
    }

    @Test
    @DisplayName("모바일 결제 정보 경로는 인증 필터를 통과하지만 세션 쿠키가 없으면 서비스가 거절")
    void publicMobileRouteStillRequiresPaymentSession() throws Exception {
        org.mockito.Mockito.when(paymentService.getMobileDetails(null))
                .thenThrow(new com.theFit.global.exception.BusinessException(
                        com.theFit.domain.payment.exception.PaymentErrorCode.PAYMENT_SESSION_INVALID));
        mockMvc.perform(get("/api/payments/mobile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_SESSION_INVALID"));
        verify(paymentService).getMobileDetails(null);
    }

    @Test
    @DisplayName("모바일 주문 조회는 서버 금액과 주문 상품 이미지 정보를 반환하고 배송지 개인정보는 포함하지 않음")
    void mobileOrderResponseContainsSnapshotItemsAndStoredAmountsOnly() throws Exception {
        when(paymentService.getMobileDetails("opaque-session-id")).thenReturn(new PaymentMobileResponse(
                "TF-1234567890abcdef", "테스트 상품", OrderStatus.PAID, 64000, 0, 64000, 64000,
                "KRW", Instant.parse("2026-12-22T05:45:00Z"), Instant.parse("2026-12-22T05:40:00Z"),
                List.of(new PaymentMobileItemResponse("테스트 상품", "https://images.example.test/item.jpg",
                        "DEFAULT", "M", 1, 64000, 64000))
        ));

        mockMvc.perform(get("/api/payments/mobile")
                        .cookie(new jakarta.servlet.http.Cookie("THEFIT_PAYMENT_SESSION", "opaque-session-id")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("PAID"))
                .andExpect(jsonPath("$.data.totalProductAmount").value(64000))
                .andExpect(jsonPath("$.data.shippingFee").value(0))
                .andExpect(jsonPath("$.data.totalAmount").value(64000))
                .andExpect(jsonPath("$.data.amount").value(64000))
                .andExpect(jsonPath("$.data.items[0].imageUrl").value("https://images.example.test/item.jpg"))
                .andExpect(jsonPath("$.data.items[0].unitPrice").value(64000))
                .andExpect(jsonPath("$.data.memberId").doesNotExist())
                .andExpect(jsonPath("$.data.recipientPhone").doesNotExist())
                .andExpect(jsonPath("$.data.addressDetail").doesNotExist())
                .andExpect(jsonPath("$.data.paymentKey").doesNotExist());
    }

    @Test
    @DisplayName("결제 Swagger 문서에 모바일 쿠키 인증과 테스트 API가 포함")
    void swaggerDocumentsPaymentRoutes() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/payments/qr'].post.summary").value("주문 QR 결제 링크 발급"))
                .andExpect(jsonPath("$.paths['/api/payments/qr/exchange'].post.summary").exists())
                .andExpect(jsonPath("$.paths['/api/payments/mobile'].get.summary").exists())
                .andExpect(jsonPath("$.paths['/api/payments/mobile/status'].get.summary").exists())
                .andExpect(jsonPath("$.paths['/api/payments/prepare'].post.summary").exists())
                .andExpect(jsonPath("$.paths['/api/payments/confirm'].post.summary").exists())
                .andExpect(jsonPath("$.components.securitySchemes.paymentSessionCookie.name")
                        .value("THEFIT_PAYMENT_SESSION"));
    }

    @Test
    @DisplayName("JWT 인증 시 QR API는 principal 회원 ID로 서비스 호출")
    void authenticatedMemberCanIssueQr() throws Exception {
        String token = authenticatedToken();
        when(paymentService.issueQr(eq(MEMBER_ID), eq("TF-1234567890abcdef")))
                .thenReturn(new PaymentQrResponse("TF-1234567890abcdef", "https://shop.test/pay/mobile#token=opaque",
                        Instant.parse("2026-12-22T05:40:00Z"), Instant.parse("2026-12-22T05:45:00Z")));
        when(sessionService.isCookieSecure()).thenReturn(true);

        mockMvc.perform(post("/api/payments/qr")
                        .header("Authorization", "Bearer " + token)
                        .header("Origin", "http://localhost:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"TF-1234567890abcdef\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentUrl").value("https://shop.test/pay/mobile#token=opaque"));
    }

    @Test
    @DisplayName("모바일 결제 승인 결과가 불명확하면 202와 처리 중 상태 반환")
    void confirmReturnsAcceptedForUnknownProviderResult() throws Exception {
        when(sessionService.resolveMobileOrderNumber("opaque-session-id")).thenReturn("TF-1234567890abcdef");
        when(paymentService.confirm(isNull(), eq("opaque-session-id"), any(PaymentConfirmRequest.class)))
                .thenReturn(new PaymentService.ConfirmOutcome(new PaymentConfirmResponse(
                        "TF-1234567890abcdef", OrderStatus.PAYMENT_PROCESSING, PaymentStatus.UNKNOWN,
                        198240, null), true));

        mockMvc.perform(post("/api/payments/confirm")
                        .cookie(new jakarta.servlet.http.Cookie("THEFIT_PAYMENT_SESSION", "opaque-session-id"))
                        .header("Origin", "http://localhost:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentKey\":\"pk_test\",\"orderId\":\"TFPG_1234567890\",\"amount\":198240}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.orderStatus").value("PAYMENT_PROCESSING"))
                .andExpect(jsonPath("$.data.paymentStatus").value("UNKNOWN"));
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
}
