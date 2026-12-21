package com.theFit.domain.cart.controller;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.domain.cart.model.dto.CartBatchCreateRequest;
import com.theFit.domain.cart.model.dto.CartBatchCreateResponse;
import com.theFit.domain.cart.model.dto.CartItemResponse;
import com.theFit.domain.cart.model.dto.CartItemUpdateRequest;
import com.theFit.domain.cart.model.dto.CartResponse;
import com.theFit.domain.cart.model.service.CartService;
import com.theFit.global.security.AccessTokenStore;
import com.theFit.global.security.JwtTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CartControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CartService cartService;

    @MockitoBean
    private AccessTokenStore accessTokenStore;

    @MockitoBean
    private MemberDao memberDao;

    @Autowired
    private JwtTokenService jwtTokenService;

    private static final String URL = "/api/cart/items";

    @Test
    @DisplayName("인증하지 않은 사용자의 장바구니 접근 차단")
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verifyNoInteractions(cartService);
    }

    @Test
    @DisplayName("잘못된 JWT는 기존 인증 오류 응답으로 차단")
    void invalidJwtIsRejected() throws Exception {
        mockMvc.perform(get(URL).header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verifyNoInteractions(cartService);
    }

    @Test
    @DisplayName("유효 JWT에서 인증 회원 ID를 장바구니 Service에 전달")
    void validJwtAuthenticatesMember() throws Exception {
        Jwt jwt = jwtTokenService.issueAccessToken(42L);
        Member member = new Member();
        member.setMemberId(42L);
        member.setRole("USER");
        member.setStatus("ACTIVE");
        when(accessTokenStore.isActive(jwt.getId(), 42L)).thenReturn(true);
        when(memberDao.findById(42L)).thenReturn(member);
        when(cartService.getItems(42L)).thenReturn(new CartResponse(List.of(), 0, 0L, 0L));

        mockMvc.perform(get(URL).header("Authorization", "Bearer " + jwt.getTokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.itemCount").value(0));

        verify(cartService).getItems(42L);
    }

    @Test
    @DisplayName("로그인 회원의 장바구니 조회 성공")
    void getItemsUsesAuthenticatedMember() throws Exception {
        when(cartService.getItems(42L)).thenReturn(new CartResponse(
                List.of(item()), 1, 2L, 78000L
        ));

        mockMvc.perform(get(URL).with(asMember(42L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].productOptionId").value(256))
                .andExpect(jsonPath("$.data.items[0].size").value("M"))
                .andExpect(jsonPath("$.data.items[0].stockQuantity").value(3))
                .andExpect(jsonPath("$.data.items[0].purchasable").value(true))
                .andExpect(jsonPath("$.data.items[0].unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.itemCount").value(1))
                .andExpect(jsonPath("$.data.totalQuantity").value(2))
                .andExpect(jsonPath("$.data.totalPrice").value(78000));

        verify(cartService).getItems(42L);
    }

    @Test
    @DisplayName("상품 옵션과 수량을 검증하고 장바구니 상품 추가")
    void addItemValidatesRequestAndUsesAuthenticatedMember() throws Exception {
        when(cartService.addItem(eq(42L), any(CartItemCreateRequest.class))).thenReturn(item());

        mockMvc.perform(post(URL)
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productOptionId\":256,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.productOptionId").value(256))
                .andExpect(jsonPath("$.data.quantity").value(2));

        verify(cartService).addItem(42L, new CartItemCreateRequest(256L, 1));

        mockMvc.perform(post(URL)
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productOptionId\":0,\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        verifyNoMoreInteractions(cartService);
    }

    @Test
    @DisplayName("착장 일괄 추가는 인증 회원 ID와 모든 옵션을 Service에 전달")
    void batchAddUsesAuthenticatedMemberAndReturnsCounts() throws Exception {
        when(cartService.addItemsBatch(eq(42L), any(CartBatchCreateRequest.class)))
                .thenReturn(new CartBatchCreateResponse(2, 2L));

        mockMvc.perform(post(URL + "/batch")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productOptionId\":256,\"quantity\":1},{\"productOptionId\":264,\"quantity\":1}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.itemCount").value(2))
                .andExpect(jsonPath("$.data.requestedQuantity").value(2));

        verify(cartService).addItemsBatch(42L, new CartBatchCreateRequest(List.of(
                new CartItemCreateRequest(256L, 1),
                new CartItemCreateRequest(264L, 1)
        )));
    }

    @Test
    @DisplayName("빈 배열, null 항목, 잘못된 중첩 값 및 20개 초과는 Controller에서 400 처리")
    void batchAddValidatesNestedItemsAndMaximum() throws Exception {
        mockMvc.perform(post(URL + "/batch")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(URL + "/batch")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[null]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(URL + "/batch")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productOptionId\":0,\"quantity\":0}]}"))
                .andExpect(status().isBadRequest());

        String tooMany = java.util.stream.IntStream.range(0, 21)
                .mapToObj(index -> "{\"productOptionId\":" + (index + 1) + ",\"quantity\":1}")
                .collect(java.util.stream.Collectors.joining(",", "{\"items\":[", "]}"));
        mockMvc.perform(post(URL + "/batch")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tooMany))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(cartService);
    }

    @Test
    @DisplayName("비인증 사용자의 일괄 등록 차단")
    void batchAddRequiresJwt() throws Exception {
        mockMvc.perform(post(URL + "/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productOptionId\":256,\"quantity\":1}]}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cartService);
    }

    @Test
    @DisplayName("수량 변경은 요청 수량을 최종 수량으로 전달")
    void updateItemQuantity() throws Exception {
        when(cartService.updateQuantity(eq(42L), eq(9L), any(CartItemUpdateRequest.class)))
                .thenReturn(item());

        mockMvc.perform(patch(URL + "/9")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cartItemId").value(1));

        verify(cartService).updateQuantity(42L, 9L, new CartItemUpdateRequest(3));
    }

    @Test
    @DisplayName("수량 0 변경은 삭제 대신 입력 오류로 거절")
    void zeroQuantityUpdateIsRejected() throws Exception {
        mockMvc.perform(patch(URL + "/9")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(cartService);
    }

    @Test
    @DisplayName("개별 항목 삭제와 회원 장바구니 비우기")
    void deleteItemAndClearCart() throws Exception {
        mockMvc.perform(delete(URL + "/9").with(asMember(42L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        mockMvc.perform(delete(URL).with(asMember(42L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(cartService).deleteItem(42L, 9L);
        verify(cartService).deleteAllItems(42L);
    }

    @Test
    @DisplayName("Swagger에 장바구니 API와 JWT 인증 및 요청 제약 문서화")
    void swaggerDocumentsCartEndpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/cart/items'].get.summary").value("장바구니 조회"))
                .andExpect(jsonPath("$.paths['/api/cart/items'].post.summary").value("장바구니 상품 추가"))
                .andExpect(jsonPath("$.paths['/api/cart/items/batch'].post.summary").value("착장 상품 일괄 장바구니 등록"))
                .andExpect(jsonPath("$.paths['/api/cart/items/batch'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/cart/items/batch'].post.requestBody.content['application/json'].examples['착장 3개 옵션 등록']").exists())
                .andExpect(jsonPath("$.paths['/api/cart/items/{cartItemId}'].patch.summary").value("장바구니 수량 변경"))
                .andExpect(jsonPath("$.paths['/api/cart/items/{cartItemId}'].delete.summary").value("장바구니 항목 삭제"))
                .andExpect(jsonPath("$.paths['/api/cart/items'].delete.summary").value("장바구니 비우기"))
                .andExpect(jsonPath("$.paths['/api/cart/items'].get.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/cart/items'].post.requestBody.content['application/json'].examples['기본 옵션 추가']").exists())
                .andExpect(jsonPath("$.paths['/api/cart/items'].post.responses['201'].content['application/json'].examples['추가된 장바구니 항목']").exists())
                .andExpect(jsonPath("$.components.schemas.CartItemCreateRequest.properties.productOptionId.type").value("integer"))
                .andExpect(jsonPath("$.components.schemas.CartItemResponse.properties.unavailableReason.enum.length()").value(4))
                .andExpect(jsonPath("$.components.schemas.CartResponse.properties.totalPrice.type").value("integer"));
    }

    private static RequestPostProcessor asMember(Long memberId) {
        return authentication(new UsernamePasswordAuthenticationToken(
                memberId,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    private static CartItemResponse item() {
        return new CartItemResponse(
                1L,
                1L,
                256L,
                "오버핏 셔츠",
                "https://example.com/shirt.jpg",
                "DEFAULT",
                "M",
                39000,
                2,
                3,
                78000L,
                false,
                true,
                null
        );
    }
}
