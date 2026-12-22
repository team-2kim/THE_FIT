package com.theFit.domain.payment.controller;

import com.theFit.domain.payment.model.dto.*;
import com.theFit.domain.payment.model.service.PaymentService;
import com.theFit.domain.payment.model.service.PaymentSessionService;
import com.theFit.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/payments")
@Tag(name = "Payment", description = "테스트 결제 준비, QR 세션, 결제 승인 및 결과 확인 API")
public class PaymentController {
    private final PaymentService paymentService;
    private final PaymentSessionService sessionService;

    @PostMapping("/qr")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "주문 QR 결제 링크 발급", description = "로그인 회원 본인의 PENDING_PAYMENT 주문에 한해 기본 5분 유효한 일회용 QR 링크를 발급합니다. 주문 만료시간을 넘지 않으며 재발급 시 이전 미사용 토큰은 폐기됩니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "QR 결제 링크 발급", content = @Content(examples = @ExampleObject(value = "{\"success\":true,\"data\":{\"orderNumber\":\"TF-...\",\"paymentUrl\":\"https://shop.example/pay/mobile#token=...\",\"qrExpiresAt\":\"2026-12-22T05:40:00Z\",\"paymentExpiresAt\":\"2026-12-22T05:45:00Z\"},\"error\":null}"))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "JWT 인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "본인 주문이 아님 또는 주문 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "주문 만료 또는 결제 불가 상태"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "QR 재발급 제한")
    })
    public ResponseEntity<ApiResponse<PaymentQrResponse>> issueQr(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody PaymentQrRequest request,
            @RequestHeader(value = "Origin", required = false) String origin
    ) {
        sessionService.requireAllowedOrigin(origin);
        return ResponseEntity.ok(ApiResponse.success(paymentService.issueQr(memberId, request.orderNumber())));
    }

    @PostMapping("/qr/exchange")
    @Operation(summary = "QR 토큰을 모바일 결제 세션으로 교환", description = "JWT 대신 QR 일회용 토큰을 검증하고 제한된 HttpOnly 결제 세션 쿠키를 발급합니다. 토큰은 Redis에서 원자적으로 소비되어 재사용할 수 없습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "모바일 세션 발급. 세션 자격은 응답 JSON이 아닌 HttpOnly 쿠키에만 전달됩니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "위조되거나 이미 사용된 QR 토큰"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "410", description = "만료된 QR 토큰 또는 주문"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Origin 불일치")
    })
    public ResponseEntity<ApiResponse<PaymentMobileSessionResponse>> exchangeQr(
            @Valid @RequestBody PaymentQrExchangeRequest request,
            @RequestHeader(value = "Origin", required = false) String origin
    ) {
        sessionService.requireAllowedOrigin(origin);
        PaymentSessionService.IssuedMobileSession session = paymentService.exchangeQr(request.token());
        long maxAge = Math.max(1, Duration.between(Instant.now(), session.expiresAt()).toSeconds());
        ResponseCookie cookie = ResponseCookie.from(PaymentSessionService.COOKIE_NAME, session.sessionId())
                .httpOnly(true)
                .secure(sessionService.isCookieSecure())
                .sameSite("Lax")
                .path("/api/payments")
                .maxAge(Duration.ofSeconds(maxAge))
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(ApiResponse.success(new PaymentMobileSessionResponse(session.orderNumber(), session.expiresAt())));
    }

    @GetMapping("/mobile")
    @SecurityRequirement(name = "paymentSessionCookie")
    @Operation(summary = "모바일 결제 대상 조회", description = "주문 전용 HttpOnly 결제 세션으로 최소 상품명·옵션·수량·금액만 반환합니다. 배송지 및 회원 정보는 포함하지 않습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "모바일 결제 정보"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "결제 세션 만료 또는 무효")
    })
    public ResponseEntity<ApiResponse<PaymentMobileResponse>> mobile(
            @CookieValue(value = PaymentSessionService.COOKIE_NAME, required = false) String sessionId
    ) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getMobileDetails(sessionId)));
    }

    @GetMapping("/mobile/status")
    @SecurityRequirement(name = "paymentSessionCookie")
    @Operation(summary = "모바일 결제 상태 조회", description = "현재 QR 세션이 허용한 주문의 상태 및 결제 금액만 반환합니다.")
    public ResponseEntity<ApiResponse<PaymentMobileStatusResponse>> mobileStatus(
            @CookieValue(value = PaymentSessionService.COOKIE_NAME, required = false) String sessionId
    ) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getMobileStatus(sessionId)));
    }

    @PostMapping("/prepare")
    @Operation(summary = "토스 결제 요청 정보 준비", description = "주문 소유 JWT 또는 모바일 결제 세션으로 서버의 결제 금액과 PG별 orderId를 준비합니다. 결제 준비만으로 주문 상태나 재고는 변경되지 않습니다. 결제창을 닫아도 주문 만료 전 재사용 가능한 READY 시도를 반환합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "토스 SDK 요청 정보 반환"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "JWT 또는 결제 세션 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "주문 만료, 결제 중 또는 금액 불일치")
    })
    public ResponseEntity<ApiResponse<PaymentPrepareResponse>> prepare(
            @AuthenticationPrincipal Long memberId,
            @CookieValue(value = PaymentSessionService.COOKIE_NAME, required = false) String sessionId,
            @Valid @RequestBody(required = false) PaymentPrepareRequest request,
            @RequestHeader(value = "Origin", required = false) String origin
    ) {
        sessionService.requireAllowedOrigin(origin);
        return ResponseEntity.ok(ApiResponse.success(paymentService.prepare(memberId, sessionId, request)));
    }

    @PostMapping("/confirm")
    @Operation(summary = "토스 결제 승인", description = "주문 소유 JWT 또는 주문 전용 모바일 세션으로 PG 승인 결과를 확인합니다. DB 트랜잭션에서 상태를 PROCESSING으로 커밋한 후 외부 승인 API를 호출하고 별도 트랜잭션으로 반영합니다. 재고 차감은 추가로 하지 않습니다. 승인 결과가 불명확하면 재고를 유지하고 상태를 조회·복구합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "승인 완료 또는 동일 승인 재요청", content = @Content(examples = @ExampleObject(value = "{\"success\":true,\"data\":{\"orderNumber\":\"TF-...\",\"orderStatus\":\"PAID\",\"paymentStatus\":\"DONE\",\"amount\":198240,\"paidAt\":\"2026-12-22T05:35:02Z\"},\"error\":null}"))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "승인 결과 불명확 또는 이미 승인 처리 중. 재고는 유지하고 reconciliation이 조회합니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "요청 필드 형식 오류"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "JWT 또는 결제 세션 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "금액·주문 식별자 불일치, 확정 실패 또는 주문 상태 충돌")
    })
    public ResponseEntity<ApiResponse<PaymentConfirmResponse>> confirm(
            @AuthenticationPrincipal Long memberId,
            @CookieValue(value = PaymentSessionService.COOKIE_NAME, required = false) String sessionId,
            @Valid @RequestBody PaymentConfirmRequest request,
            @RequestHeader(value = "Origin", required = false) String origin
    ) {
        sessionService.requireAllowedOrigin(origin);
        PaymentService.ConfirmOutcome result = paymentService.confirm(memberId, sessionId, request);
        return ResponseEntity.status(result.pending() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .body(ApiResponse.success(result.response()));
    }
}
