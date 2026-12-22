package com.theFit.domain.payment.client;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.theFit.domain.payment.config.TossPaymentProperties;
import com.theFit.domain.payment.exception.PaymentErrorCode;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Component
@RequiredArgsConstructor
@Slf4j
public class TossPaymentClient {
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final RestClient tossPaymentRestClient;
    private final TossPaymentProperties properties;

    public TossPaymentResponse confirm(String paymentKey, String orderId, int amount, String idempotencyKey) {
        requireTestSecret();
        var uri = TossPaymentApi.uri("/v1/payments/confirm");
        try {
            ResponseEntity<byte[]> response = tossPaymentRestClient.post()
                    .uri(uri)
                    .header("Authorization", basicAuthorization())
                    .header("Idempotency-Key", idempotencyKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(new ConfirmBody(paymentKey, orderId, amount))
                    .retrieve()
                    .toEntity(byte[].class);
            return decodeResponse("confirm", "POST", uri, response);
        } catch (RestClientResponseException exception) {
            throw translate("confirm", "POST", uri, exception);
        } catch (RestClientException exception) {
            throw transportFailure("confirm", "POST", uri, exception);
        }
    }

    public TossPaymentResponse findByPaymentKey(String paymentKey) {
        requireTestSecret();
        var uri = TossPaymentApi.uri("/v1/payments/{paymentKey}", paymentKey);
        try {
            ResponseEntity<byte[]> response = tossPaymentRestClient.get()
                    .uri(uri)
                    .header("Authorization", basicAuthorization())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toEntity(byte[].class);
            return decodeResponse("find-by-payment-key", "GET", uri, response);
        } catch (RestClientResponseException exception) {
            throw translate("find-by-payment-key", "GET", uri, exception);
        } catch (RestClientException exception) {
            throw transportFailure("find-by-payment-key", "GET", uri, exception);
        }
    }

    public TossPaymentResponse findByOrderId(String orderId) {
        requireTestSecret();
        var uri = TossPaymentApi.uri("/v1/payments/orders/{orderId}", orderId);
        try {
            ResponseEntity<byte[]> response = tossPaymentRestClient.get()
                    .uri(uri)
                    .header("Authorization", basicAuthorization())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toEntity(byte[].class);
            return decodeResponse("find-by-order-id", "GET", uri, response);
        } catch (RestClientResponseException exception) {
            throw translate("find-by-order-id", "GET", uri, exception);
        } catch (RestClientException exception) {
            throw transportFailure("find-by-order-id", "GET", uri, exception);
        }
    }

    public TossPaymentResponse cancel(String paymentKey, String cancelReason, String idempotencyKey) {
        requireTestSecret();
        var uri = TossPaymentApi.uri("/v1/payments/{paymentKey}/cancel", paymentKey);
        try {
            ResponseEntity<byte[]> response = tossPaymentRestClient.post()
                    .uri(uri)
                    .header("Authorization", basicAuthorization())
                    .header("Idempotency-Key", idempotencyKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(new CancelBody(cancelReason))
                    .retrieve()
                    .toEntity(byte[].class);
            return decodeResponse("cancel", "POST", uri, response);
        } catch (RestClientResponseException exception) {
            throw translate("cancel", "POST", uri, exception);
        } catch (RestClientException exception) {
            throw transportFailure("cancel", "POST", uri, exception);
        }
    }

    private TossProviderException translate(String operation, String method, URI uri,
                                            RestClientResponseException exception) {
        HttpStatusCode status = exception.getStatusCode();
        int value = status.value();
        byte[] body = exception.getResponseBodyAsByteArray();
        String contentType = safeContentType(exception.getResponseHeaders());
        String bodyFormat = bodyFormat(body, contentType);
        String code = readProviderCode(body);
        boolean ambiguousCode = (code != null && code.startsWith("ALREADY_"))
                || "DUPLICATED_ORDER_ID".equals(code)
                || "DUPLICATED_REQUEST".equals(code)
                || "PROVIDER_ERROR".equals(code);
        boolean authenticationRejected = value == 401
                && "UNAUTHORIZED_KEY".equals(code);
        boolean basicAuthFormatRejected = value == 403 && "INCORRECT_BASIC_AUTH_FORMAT".equals(code);
        boolean ipPolicyRejected = value == 403 && "API_KEY_ACCESS_DENIED".equals(code);
        boolean definitive = !ambiguousCode && (value == 400 || authenticationRejected
                || basicAuthFormatRejected || ipPolicyRejected
                || (value == 403 && code != null && (code.startsWith("REJECT_")
                || "EXCEED_MAX_AUTH_COUNT".equals(code) || "SUSPECTED_PHISHING_PAYMENT".equals(code))));
        String exceptionClass = exception.getClass().getSimpleName();
        log.warn("Toss API HTTP response: stage={} method={} host={} path={} httpStatus={} contentType={} " +
                        "bodyBytes={} bodyFormat={} tossCode={} exceptionClass={}",
                operation, method, safeHost(uri), TossPaymentApi.maskedPath(uri), value, contentType,
                body.length, bodyFormat, code, exceptionClass);
        return new TossProviderException(value, definitive, value == 404, code, operation, exceptionClass);
    }

    private TossPaymentResponse decodeResponse(String operation, String method, URI uri,
                                               ResponseEntity<byte[]> response) {
        byte[] body = response.getBody() == null ? new byte[0] : response.getBody();
        String contentType = safeContentType(response.getHeaders());
        if (body.length == 0) {
            log.warn("Toss API response decoding failed: stage={} method={} host={} path={} httpStatus={} " +
                            "contentType={} bodyBytes=0 bodyFormat=empty tossCode=none exceptionClass=EmptyProviderBody",
                    operation, method, safeHost(uri), TossPaymentApi.maskedPath(uri),
                    response.getStatusCode().value(), contentType);
            throw new TossProviderException(response.getStatusCode().value(), false, false,
                    null, operation, "EmptyProviderBody");
        }
        try {
            return JSON.readValue(body, TossPaymentResponse.class);
        } catch (IOException exception) {
            String exceptionClass = exception.getClass().getSimpleName();
            log.warn("Toss API response decoding failed: stage={} method={} host={} path={} httpStatus={} " +
                            "contentType={} bodyBytes={} bodyFormat={} tossCode={} exceptionClass={}",
                    operation, method, safeHost(uri), TossPaymentApi.maskedPath(uri),
                    response.getStatusCode().value(), contentType, body.length, bodyFormat(body, contentType),
                    readProviderCode(body), exceptionClass);
            throw new TossProviderException(response.getStatusCode().value(), false, false,
                    readProviderCode(body), operation, exceptionClass);
        }
    }

    private TossProviderException transportFailure(String operation, String method, URI uri,
                                                   RestClientException exception) {
        String exceptionClass = exception.getClass().getSimpleName();
        Throwable cause = exception.getCause();
        String causeClass = cause == null ? "none" : cause.getClass().getSimpleName();
        log.warn("Toss API transport or response decoding failed: stage={} method={} host={} path={} " +
                        "httpStatus=0 contentType=unavailable bodyBytes=unavailable bodyFormat=unavailable " +
                        "tossCode=none exceptionClass={} causeClass={}",
                operation, method, safeHost(uri), TossPaymentApi.maskedPath(uri), exceptionClass, causeClass);
        return new TossProviderException(0, false, false, null, operation, exceptionClass);
    }

    private String readProviderCode(byte[] body) {
        if (body.length == 0) return null;
        try {
            JsonNode root = JSON.readTree(body);
            JsonNode code = root == null ? null : root.get("code");
            if (code == null || !code.isTextual()) return null;
            String value = code.textValue();
            return value.matches("[A-Z0-9_]{1,100}") ? value : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String bodyFormat(byte[] body, String contentType) {
        if (body.length == 0) return "empty";
        try {
            JsonNode root = JSON.readTree(body);
            if (root == null) return "invalid_json";
            return root.isObject() && root.has("code") ? "json_with_code" : "json_without_code";
        } catch (Exception ignored) {
            return contentType.toLowerCase(java.util.Locale.ROOT).contains("json")
                    ? "invalid_json" : "non_json";
        }
    }

    private String safeHost(URI uri) {
        return uri.getHost() == null ? "unknown" : uri.getHost();
    }

    private String safeContentType(HttpHeaders headers) {
        if (headers == null) return "none";
        String value = headers.getFirst(HttpHeaders.CONTENT_TYPE);
        if (value == null || value.isBlank()) return "none";
        String safe = value.replaceAll("[\\p{Cntrl}]", "?");
        return safe.length() > 100 ? safe.substring(0, 100) : safe;
    }

    private String basicAuthorization() {
        String encoded = Base64.getEncoder().encodeToString(
                (properties.tossSecretKey() + ":").getBytes(StandardCharsets.UTF_8)
        );
        return "Basic " + encoded;
    }

    private void requireTestSecret() {
        String secret = properties.tossSecretKey();
        if (secret == null || secret.isBlank()) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_NOT_CONFIGURED);
        }
        if (!secret.startsWith("test_sk_")) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TEST_KEY_REQUIRED);
        }
    }

    public void validateConfigured() {
        requireTestSecret();
    }

    private record ConfirmBody(String paymentKey, String orderId, int amount) {
    }

    private record CancelBody(String cancelReason) {
    }
}
