package com.theFit.domain.payment.client;

import org.springframework.web.util.DefaultUriBuilderFactory;

import java.net.URI;

/** Shared Toss API origin and URI expansion for the production client and its path tests. */
public final class TossPaymentApi {
    public static final String BASE_URL = "https://api.tosspayments.com";

    private static final DefaultUriBuilderFactory URI_FACTORY = createUriFactory();

    private TossPaymentApi() {
    }

    static URI uri(String pathTemplate, Object... variables) {
        return URI_FACTORY.expand(pathTemplate, variables);
    }

    static String maskedPath(URI uri) {
        String path = uri.getRawPath();
        if ("/v1/payments/confirm".equals(path)) return path;
        if (path != null && path.startsWith("/v1/payments/") && path.endsWith("/cancel")) {
            return "/v1/payments/{paymentKey}/cancel";
        }
        if (path != null && path.startsWith("/v1/payments/orders/")) {
            return "/v1/payments/orders/{orderId}";
        }
        if (path != null && path.startsWith("/v1/payments/")) {
            return "/v1/payments/{paymentKey}";
        }
        return "/unrecognized";
    }

    private static DefaultUriBuilderFactory createUriFactory() {
        DefaultUriBuilderFactory factory = new DefaultUriBuilderFactory(BASE_URL);
        factory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.TEMPLATE_AND_VALUES);
        return factory;
    }
}
