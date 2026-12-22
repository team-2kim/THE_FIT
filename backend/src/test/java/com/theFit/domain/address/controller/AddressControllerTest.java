package com.theFit.domain.address.controller;

import com.theFit.domain.address.model.dto.AddressCreateRequest;
import com.theFit.domain.address.model.dto.AddressResponse;
import com.theFit.domain.address.model.dto.AddressUpdateRequest;
import com.theFit.domain.address.model.service.AddressService;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.global.security.AccessTokenStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@AutoConfigureMockMvc
class AddressControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AddressService addressService;

    @MockitoBean
    private AccessTokenStore accessTokenStore;

    @MockitoBean
    private MemberDao memberDao;

    @Test
    @DisplayName("인증 회원은 배송지 6개 API를 사용할 수 있음")
    void authenticatedMemberCanUseAddressEndpoints() throws Exception {
        when(addressService.getAddresses(42L)).thenReturn(List.of(address(1L, true)));
        when(addressService.getAddress(42L, 1L)).thenReturn(address(1L, true));
        when(addressService.createAddress(eq(42L), any(AddressCreateRequest.class)))
                .thenReturn(address(2L, false));
        when(addressService.updateAddress(eq(42L), eq(1L), any(AddressUpdateRequest.class)))
                .thenReturn(address(1L, true));
        when(addressService.setDefaultAddress(42L, 1L)).thenReturn(address(1L, true));

        mockMvc.perform(get("/api/addresses").with(asMember(42L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].addressId").value(1))
                .andExpect(jsonPath("$.data[0].postalCode").value("06236"));

        mockMvc.perform(get("/api/addresses/1").with(asMember(42L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isDefault").value(true));

        mockMvc.perform(post("/api/addresses")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.addressId").value(2));

        mockMvc.perform(patch("/api/addresses/1")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressDetail\":null}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/addresses/1/default").with(asMember(42L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isDefault").value(true));

        mockMvc.perform(delete("/api/addresses/1").with(asMember(42L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(addressService).getAddresses(42L);
        verify(addressService).getAddress(42L, 1L);
        verify(addressService).createAddress(eq(42L), any(AddressCreateRequest.class));
        ArgumentCaptor<AddressUpdateRequest> update = ArgumentCaptor.forClass(AddressUpdateRequest.class);
        verify(addressService).updateAddress(eq(42L), eq(1L), update.capture());
        assertTrue(update.getValue().isAddressDetailProvided());
        assertNull(update.getValue().getAddressDetail());
        verify(addressService).setDefaultAddress(42L, 1L);
        verify(addressService).deleteAddress(42L, 1L);
    }

    @Test
    @DisplayName("비인증 회원은 배송지 API에 접근할 수 없음")
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/addresses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        verifyNoInteractions(addressService);
    }

    @Test
    @DisplayName("전화번호와 우편번호 오류는 400으로 반환")
    void invalidCreateRequestIsRejected() throws Exception {
        mockMvc.perform(post("/api/addresses")
                        .with(asMember(42L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody().replace("06236", "6236")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(addressService);
    }

    @Test
    @DisplayName("Swagger에 배송지 API와 JWT 인증 및 요청 제약 문서화")
    void swaggerDocumentsAddressEndpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/addresses'].get.summary").value("배송지 목록 조회"))
                .andExpect(jsonPath("$.paths['/api/addresses'].post.summary").value("배송지 등록"))
                .andExpect(jsonPath("$.paths['/api/addresses'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/addresses/{addressId}'].get.summary").value("배송지 상세 조회"))
                .andExpect(jsonPath("$.paths['/api/addresses/{addressId}'].patch.summary").value("배송지 수정"))
                .andExpect(jsonPath("$.paths['/api/addresses/{addressId}'].delete.summary").value("배송지 삭제"))
                .andExpect(jsonPath("$.paths['/api/addresses/{addressId}/default'].patch.summary").value("기본 배송지 지정"))
                .andExpect(jsonPath("$.components.schemas.AddressCreateRequest.properties.postalCode.pattern").value("\\s*\\d{5}\\s*"));
    }

    private static RequestPostProcessor asMember(Long memberId) {
        return authentication(new UsernamePasswordAuthenticationToken(
                        memberId,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    private static AddressResponse address(Long id, boolean isDefault) {
        return new AddressResponse(
                id, "집", "홍길동", "01012345678", "06236", "서울특별시 강남구 테헤란로 123",
                "101동 1001호", isDefault
        );
    }

    private static String createBody() {
        return """
                {"addressName":"집","recipientName":"홍길동","recipientPhone":" 010-1234-5678 ","postalCode":" 06236 ","address":"서울특별시 강남구 테헤란로 123","addressDetail":"101동 1001호","isDefault":true}
                """;
    }
}
