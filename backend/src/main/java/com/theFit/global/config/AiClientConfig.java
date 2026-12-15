package com.theFit.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class AiClientConfig {

    // 체형 분석
    @Bean
    @Primary
    public RestClient aiRestClient(
            @Value("${app.ai.base-url}") String baseUrl,
            @Value("${app.ai.service-token}") String serviceToken,
            @Value("${app.ai.connect-timeout}") Duration connectTimeout,
            @Value("${app.ai.read-timeout}") Duration readTimeout
    ) {

        return createRestClient(
                baseUrl,
                serviceToken,
                connectTimeout,
                readTimeout
        );
    }

    // 가상 피팅
    @Bean
    public RestClient virtualFittingRestClient(
            @Value("${app.ai.base-url}") String baseUrl,
            @Value("${app.ai.virtual-fitting.service-token}") String serviceToken,
            @Value("${app.ai.connect-timeout}") Duration connectTimeout,
            @Value("${app.ai.virtual-fitting.read-timeout}") Duration readTimeout
    ) {

        return createRestClient(
                baseUrl,
                serviceToken,
                connectTimeout,
                readTimeout
        );
    }

    // 스타일링 리포트
    @Bean
    public RestClient stylingReportRestClient(
            @Value("${app.ai.base-url}") String baseUrl,
            @Value("${app.ai.styling-report.service-token}") String serviceToken,
            @Value("${app.ai.connect-timeout}") Duration connectTimeout,
            @Value("${app.ai.styling-report.read-timeout}") Duration readTimeout
    ) {

        return createRestClient(
                baseUrl,
                serviceToken,
                connectTimeout,
                readTimeout
        );
    }

    // 공통 RestClient 생성
    private RestClient createRestClient(
            String baseUrl,
            String serviceToken,
            Duration connectTimeout,
            Duration readTimeout
    ) {

        SimpleClientHttpRequestFactory factory =
                new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory);

        if (serviceToken != null && !serviceToken.isBlank()) {
            builder.defaultHeader(
                    "Authorization",
                    "Bearer " + serviceToken
            );
        }

        return builder.build();
    }
}