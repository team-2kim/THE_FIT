package com.theFit.domain.payment.client;

import com.theFit.domain.payment.config.PaymentClientConfig;
import com.theFit.domain.payment.config.TossPaymentProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class TossPaymentClientTest {
    @Test
    void sendsFullCancellationToExactTossEndpointWithSeparateIdempotencyKey() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(10));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);

        server.expect(requestTo("https://api.tosspayments.com/v1/payments/pk_test-123/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "THEFIT_CANCEL_immutable-key"))
                .andExpect(content().json("{\"cancelReason\":\"단순 변심\"}"))
                .andRespond(withSuccess("""
                        {"version":"2024-06-01","paymentKey":"pk_test-123","orderId":"TFPG_1234567890",
                         "status":"CANCELED","currency":"KRW","totalAmount":12900,"balanceAmount":0,
                         "cancels":[{"cancelAmount":12900,"cancelReason":"단순 변심",
                         "canceledAt":"2026-12-23T01:00:00+00:00","transactionKey":"tx_test_123","cancelStatus":"DONE"}]}
                        """, MediaType.APPLICATION_JSON));

        var response = client.cancel("pk_test-123", "단순 변심", "THEFIT_CANCEL_immutable-key");

        assertEquals("CANCELED", response.status());
        assertEquals(0, response.balanceAmount());
        assertEquals("DONE", response.cancels().getFirst().cancelStatus());
        assertEquals("tx_test_123", response.cancels().getFirst().transactionKey());
        server.verify();
    }

    @Test
    void usesApiIndividualTestKeyBasicAuthAndStableIdempotencyHeader() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(10));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        String basic = "Basic " + Base64.getEncoder().encodeToString(
                "test_sk_test-value:".getBytes(StandardCharsets.UTF_8));

        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", basic))
                .andExpect(header("Idempotency-Key", "payment-attempt-uuid"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"paymentKey\":\"pk_test\",\"orderId\":\"TFPG_1234567890\",\"amount\":12900}"))
                .andRespond(withSuccess("""
                        {"version":"2024-06-01","paymentKey":"pk_test","orderId":"TFPG_1234567890","orderName":"테스트 상품","status":"DONE","method":"카드","currency":"KRW","totalAmount":12900,"approvedAt":"2026-12-22T05:35:02+00:00"}
                        """, MediaType.APPLICATION_JSON));

        var response = client.confirm("pk_test", "TFPG_1234567890", 12900, "payment-attempt-uuid");

        assertEquals("DONE", response.status());
        assertEquals(12900, response.totalAmount());
        server.verify();
    }

    @Test
    void alreadyProcessedAndProviderErrorsRemainAmbiguousForReconciliation() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(10));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"ALREADY_PROCESSED_PAYMENT\",\"message\":\"sensitive body is not exposed\"}"));

        TossProviderException exception = org.junit.jupiter.api.Assertions.assertThrows(TossProviderException.class,
                () -> client.confirm("pk_test", "TFPG_1234567890", 12900, "payment-attempt-uuid"));

        assertEquals("ALREADY_PROCESSED_PAYMENT", exception.getProviderCode());
        org.junit.jupiter.api.Assertions.assertFalse(exception.isDefinitiveRejection());
        server.verify();
    }

    @Test
    void unauthorizedProviderResponseRetainsOnlySafeDiagnosticMetadata() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(60));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"UNAUTHORIZED_KEY\",\"message\":\"do not retain this body\"}"));

        TossProviderException exception = org.junit.jupiter.api.Assertions.assertThrows(TossProviderException.class,
                () -> client.confirm("payment-key-secret", "TFPG_1234567890", 12900, "attempt-uuid"));

        assertEquals(401, exception.getStatusCode());
        assertEquals("UNAUTHORIZED_KEY", exception.getProviderCode());
        assertEquals("confirm", exception.getOperation());
        assertEquals("Unauthorized", exception.getExceptionClass());
        assertEquals(true, exception.isDefinitiveRejection());
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("payment-key-secret"));
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("do not retain"));
        server.verify();
    }

    @Test
    void providerServerErrorIsMarkedAmbiguousAndIncludesOnlySafeMetadata() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(60));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"PROVIDER_ERROR\",\"message\":\"private detail\"}"));

        TossProviderException exception = org.junit.jupiter.api.Assertions.assertThrows(TossProviderException.class,
                () -> client.confirm("payment-key-secret", "TFPG_1234567890", 12900, "attempt-uuid"));

        assertEquals(503, exception.getStatusCode());
        assertEquals("PROVIDER_ERROR", exception.getProviderCode());
        assertEquals("confirm", exception.getOperation());
        assertEquals("ServiceUnavailable", exception.getExceptionClass());
        org.junit.jupiter.api.Assertions.assertFalse(exception.isDefinitiveRejection());
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("payment-key-secret"));
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("private detail"));
        server.verify();
    }

    @Test
    void incorrectBasicAuthorizationFormatIsAProviderRejectedRequest() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(60));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.FORBIDDEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"INCORRECT_BASIC_AUTH_FORMAT\",\"message\":\"private detail\"}"));

        TossProviderException exception = org.junit.jupiter.api.Assertions.assertThrows(TossProviderException.class,
                () -> client.confirm("payment-key-secret", "TFPG_1234567890", 12900, "attempt-uuid"));

        assertEquals(403, exception.getStatusCode());
        assertEquals("INCORRECT_BASIC_AUTH_FORMAT", exception.getProviderCode());
        org.junit.jupiter.api.Assertions.assertTrue(exception.isDefinitiveRejection());
        server.verify();
    }

    @Test
    void mapsKakaoPayPaymentResponseWithoutFailingOnAdditionalNestedFields() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(60));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"version":"2024-06-01","paymentKey":"pk_kakao","orderId":"TFPG_1234567890",
                         "orderName":"THE FIT 상품","status":"DONE","method":"간편결제","currency":"KRW",
                         "totalAmount":421040,"approvedAt":"2026-12-22T21:00:00+09:00",
                         "easyPay":{"provider":"카카오페이","amount":421040,"discountAmount":0}}
                        """, MediaType.APPLICATION_JSON));

        var response = client.confirm("pk_kakao", "TFPG_1234567890", 421040, "attempt-uuid");

        assertEquals("간편결제", response.method());
        assertEquals("DONE", response.status());
        assertEquals(421040, response.totalAmount());
        assertEquals("2026-12-22T12:00:00Z", response.approvedAt().toInstant().toString());
        server.verify();
    }

    @Test
    void productionUriConfigurationUsesExactTossLookupPathsAndMapsExpiredNullableFields() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(30));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        String basic = "Basic " + Base64.getEncoder().encodeToString(
                "test_sk_test-value:".getBytes(StandardCharsets.UTF_8));

        server.expect(requestTo("https://api.tosspayments.com/v1/payments/orders/TFPG_1234567890"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", basic))
                .andExpect(header("Accept", MediaType.APPLICATION_JSON_VALUE))
                .andRespond(withSuccess("""
                        {"version":"2024-06-01","paymentKey":null,"orderId":"TFPG_1234567890",
                         "orderName":"THE FIT 상품","status":"EXPIRED","method":null,"currency":"KRW",
                         "totalAmount":421040,"approvedAt":null}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/tgen_payment_key_123"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", basic))
                .andRespond(withSuccess("""
                        {"version":"2024-06-01","paymentKey":"tgen_payment_key_123","orderId":"TFPG_1234567890",
                         "orderName":"THE FIT 상품","status":"EXPIRED","method":null,"currency":"KRW",
                         "totalAmount":421040,"approvedAt":null}
                        """, MediaType.APPLICATION_JSON));

        var byOrder = client.findByOrderId("TFPG_1234567890");
        var byKey = client.findByPaymentKey("tgen_payment_key_123");

        assertEquals("EXPIRED", byOrder.status());
        assertEquals("TFPG_1234567890", byOrder.orderId());
        assertEquals(421040, byOrder.totalAmount());
        assertEquals("KRW", byOrder.currency());
        assertEquals(null, byOrder.method());
        assertEquals(null, byOrder.approvedAt());
        assertEquals("EXPIRED", byKey.status());
        server.verify();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void html404WithoutProviderJsonCodeIsClassifiedAsNotFoundWithoutExposingBody(CapturedOutput output) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(30));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/orders/TFPG_1234567890"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.TEXT_HTML)
                        .body("<html>not found safely</html>"));

        TossProviderException failure = org.junit.jupiter.api.Assertions.assertThrows(TossProviderException.class,
                () -> client.findByOrderId("TFPG_1234567890"));

        assertEquals(404, failure.getStatusCode());
        assertEquals(null, failure.getProviderCode());
        assertEquals(true, failure.isNotFound());
        org.junit.jupiter.api.Assertions.assertFalse(failure.getMessage().contains("not found safely"));
        assertTrue(output.getOut().contains("host=api.tosspayments.com path=/v1/payments/orders/{orderId}"));
        assertTrue(output.getOut().contains("httpStatus=404 contentType=text/html bodyBytes=29 " +
                "bodyFormat=non_json tossCode=null"));
        assertFalse(output.getOut().contains("not found safely"));
        assertFalse(output.getOut().contains("TFPG_1234567890"));
        assertFalse(output.getOut().contains("test_sk_test-value"));
        server.verify();
    }

    @Test
    void malformedSuccessfulResponseIsReportedAsDecodeFailureWithoutReturningUnknownFields() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TossPaymentProperties properties = new TossPaymentProperties(
                "test_sk_test-value", "https://shop.example", Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60), 100, 10, 2,
                "2024-06-01", true, Duration.ofSeconds(3), Duration.ofSeconds(30));
        TossPaymentClient client = new TossPaymentClient(
                new PaymentClientConfig().configureBaseUrl(builder).build(), properties);
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/orders/TFPG_1234567890"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{not-json-and-not-logged}", MediaType.APPLICATION_JSON));

        TossProviderException failure = org.junit.jupiter.api.Assertions.assertThrows(TossProviderException.class,
                () -> client.findByOrderId("TFPG_1234567890"));

        assertEquals(200, failure.getStatusCode());
        assertEquals("find-by-order-id", failure.getOperation());
        assertEquals("JsonParseException", failure.getExceptionClass());
        org.junit.jupiter.api.Assertions.assertFalse(failure.getMessage().contains("not-json"));
        server.verify();
    }
}
