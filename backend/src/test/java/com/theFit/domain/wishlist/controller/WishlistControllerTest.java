package com.theFit.domain.wishlist.controller;

import com.theFit.domain.wishlist.model.service.WishlistService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@SpringBootTest
@AutoConfigureMockMvc
class WishlistControllerTest {
    private static final String URL = "/api/wishlists";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WishlistService wishlistService;

    @Test
    @DisplayName("비회원의 찜 전체 해제를 차단")
    void unauthenticatedClearIsRejected() throws Exception {
        mockMvc.perform(delete(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verifyNoInteractions(wishlistService);
    }

    @Test
    @DisplayName("JWT principal의 회원 ID로 찜 전체 해제")
    void clearsAuthenticatedMembersWishlist() throws Exception {
        mockMvc.perform(delete(URL).with(asMember(42L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(wishlistService).removeAllWishlists(42L);
    }

    @Test
    @DisplayName("찜 전체 해제 API는 Swagger에 인증된 DELETE 작업으로 표시")
    void documentsClearWishlist() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/wishlists'].delete.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/wishlists'].delete.summary").value("찜 전체 해제"));
    }

    private static RequestPostProcessor asMember(Long memberId) {
        return authentication(new UsernamePasswordAuthenticationToken(
                memberId,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }
}
