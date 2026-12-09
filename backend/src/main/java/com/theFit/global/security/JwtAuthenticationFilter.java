package com.theFit.global.security;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.response.ApiResponse;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.filter.OncePerRequestFilter;

import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
public class JwtAuthenticationFilter
        extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;
    private final AccessTokenStore accessTokenStore;
    private final MemberDao memberDao;
    private final JsonMapper jsonMapper;

    @Override
    protected boolean shouldNotFilter(
            HttpServletRequest request
    ) {

        String path = request.getServletPath();
        String method = request.getMethod();

        return ("POST".equals(method)
                && ("/api/auth/signup".equals(path)
                || "/api/auth/login".equals(path)))

                || ("GET".equals(method)
                && "/api/auth/email-availability".equals(path))

                || path.startsWith("/swagger-ui/")
                || "/swagger-ui.html".equals(path)
                || "/v3/api-docs".equals(path)
                || path.startsWith("/v3/api-docs/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authorization = request.getHeader(
                HttpHeaders.AUTHORIZATION
        );

        // Authorization 헤더가 없는 경우
        if (authorization == null) {
            filterChain.doFilter(request, response);
            return;
        }

        // Bearer 형식 검증
        if (!authorization.regionMatches(
                true, 0, "Bearer ", 0, 7
        )) {
            writeError(response, CommonErrorCode.UNAUTHORIZED);
            return;
        }

        String token = authorization.substring(7);

        if (token.isBlank()) {
            writeError(response, CommonErrorCode.UNAUTHORIZED);
            return;
        }

        try {
            // 1. JWT 서명 및 만료 검증
            Jwt jwt = jwtTokenService.decode(token);

            Long memberId = Long.valueOf(jwt.getSubject());

            // 2. Redis 활성 토큰 확인
            if (!accessTokenStore.isActive(
                    jwt.getId(), memberId
            )) {
                writeError(
                        response,
                        CommonErrorCode.UNAUTHORIZED
                );
                return;
            }

            // 3. 회원 조회 및 상태 확인
            Member member = memberDao.findById(memberId);

            if (member == null
                    || !"ACTIVE".equals(member.getStatus())) {

                writeError(
                        response,
                        CommonErrorCode.UNAUTHORIZED
                );
                return;
            }

            // 4. 회원 권한 확인
            String role = member.getRole();

            if (!"USER".equals(role)
                    && !"ADMIN".equals(role)) {

                writeError(
                        response,
                        CommonErrorCode.UNAUTHORIZED
                );
                return;
            }

            // 5. 인증 객체 생성
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            memberId,
                            null,
                            List.of(
                                    new SimpleGrantedAuthority(
                                            "ROLE_" + role
                                    )
                            )
                    );

            // 로그아웃 시 사용할 토큰 식별자
            authentication.setDetails(jwt.getId());

            // 6. SecurityContext에 인증 정보 등록
            SecurityContext context =
                    SecurityContextHolder.createEmptyContext();

            context.setAuthentication(authentication);

            SecurityContextHolder.setContext(context);

        } catch (JwtException | NumberFormatException e) {

            writeError(
                    response,
                    CommonErrorCode.UNAUTHORIZED
            );
            return;

        } catch (RuntimeException e) {

            log.error(
                    "JWT authentication failed: {}",
                    e.getClass().getSimpleName()
            );

            writeError(
                    response,
                    CommonErrorCode.INTERNAL_SERVER_ERROR
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    // 공통 에러 응답
    private void writeError(
            HttpServletResponse response,
            CommonErrorCode errorCode
    ) throws IOException {

        SecurityContextHolder.clearContext();

        response.setStatus(
                errorCode.getHttpStatus().value()
        );

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (errorCode == CommonErrorCode.UNAUTHORIZED) {
            response.setHeader(
                    HttpHeaders.WWW_AUTHENTICATE,
                    "Bearer"
            );
        }

        jsonMapper.writeValue(
                response.getOutputStream(),
                ApiResponse.error(
                        errorCode.getCode(),
                        errorCode.getMessage()
                )
        );
    }
}