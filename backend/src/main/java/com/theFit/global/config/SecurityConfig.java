package com.theFit.global.config;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.global.security.JwtTokenService;
import com.theFit.global.security.AccessTokenStore;
import com.theFit.global.security.JwtAuthenticationFilter;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.response.ApiResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JsonMapper jsonMapper,
            JwtTokenService jwtTokenService,
            AccessTokenStore accessTokenStore,
            MemberDao memberDao
    ) throws Exception {

        JwtAuthenticationFilter jwtAuthenticationFilter =
                new JwtAuthenticationFilter(
                        jwtTokenService,
                        accessTokenStore,
                        memberDao,
                        jsonMapper
                );

        http
                // CSRF 보호 비활성화
                .csrf(AbstractHttpConfigurer::disable)

                // 기본 로그인 방식 비활성화
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)

                // 세션 기반 인증 사용 안 함
                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                // API 접근 권한 설정
                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/signup",
                                "/api/auth/login"
                        ).permitAll()

                        // 결제 모바일 진입은 쿠키 결제 세션을 Controller/Service에서 반드시 검증합니다.
                        .requestMatchers(HttpMethod.POST, "/api/payments/qr/exchange").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/payments/mobile", "/api/payments/mobile/status").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/payments/prepare", "/api/payments/confirm").permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/auth/email-availability"
                        ).permitAll()

                        .requestMatchers(
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs",
                                "/v3/api-docs/**"
                        ).permitAll()

                        // 비회원 상품 탐색 허용
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/categories",
                                "/api/styles",
                                "/api/products",
                                "/api/products/{productId}"
                        ).permitAll()

                        .anyRequest().authenticated()
                )

                // 인증 및 인가 실패 응답
                .exceptionHandling(exception -> exception

                        .authenticationEntryPoint(
                                (request, response, e) -> {

                                    CommonErrorCode errorCode =
                                            CommonErrorCode.UNAUTHORIZED;

                                    response.setStatus(
                                            errorCode.getHttpStatus().value()
                                    );

                                    response.setContentType(
                                            MediaType.APPLICATION_JSON_VALUE
                                    );

                                    response.setCharacterEncoding(
                                            StandardCharsets.UTF_8.name()
                                    );

                                    jsonMapper.writeValue(
                                            response.getOutputStream(),
                                            ApiResponse.error(
                                                    errorCode.getCode(),
                                                    errorCode.getMessage()
                                            )
                                    );
                                }
                        )

                        .accessDeniedHandler(
                                (request, response, e) -> {

                                    CommonErrorCode errorCode =
                                            CommonErrorCode.ACCESS_DENIED;

                                    response.setStatus(
                                            errorCode.getHttpStatus().value()
                                    );

                                    response.setContentType(
                                            MediaType.APPLICATION_JSON_VALUE
                                    );

                                    response.setCharacterEncoding(
                                            StandardCharsets.UTF_8.name()
                                    );

                                    jsonMapper.writeValue(
                                            response.getOutputStream(),
                                            ApiResponse.error(
                                                    errorCode.getCode(),
                                                    errorCode.getMessage()
                                            )
                                    );
                                }
                        )
                );

        http.addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
        );

        return http.build();
    }
}
