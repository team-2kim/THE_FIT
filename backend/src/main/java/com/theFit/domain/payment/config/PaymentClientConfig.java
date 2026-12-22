package com.theFit.domain.payment.config;

import com.theFit.domain.payment.client.TossPaymentApi;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Configuration
@EnableConfigurationProperties(TossPaymentProperties.class)
public class PaymentClientConfig {

    @Bean
    public RestClient tossPaymentRestClient(RestClient.Builder builder, TossPaymentProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return configureBaseUrl(builder)
                .requestFactory(requestFactory)
                .build();
    }

    /** Shared with the HTTP contract test so it exercises the production API origin. */
    public RestClient.Builder configureBaseUrl(RestClient.Builder builder) {
        return builder.baseUrl(TossPaymentApi.BASE_URL);
    }
}
