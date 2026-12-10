package com.theFit.domain.memberimage.controller;

import com.theFit.domain.memberimage.model.dto.*;
import com.theFit.domain.memberimage.model.service.MemberImageService;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.security.AccessTokenStore;
import com.theFit.global.security.JwtTokenService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MemberImageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private MemberImageService memberImageService;

    @MockitoBean
    private MemberDao memberDao;

    @MockitoBean
    private AccessTokenStore accessTokenStore;

    private static final String URL =
            "/api/members/me/images";

    @Test
    @DisplayName("전신사진 등록 성공")
    void uploadSuccess() throws Exception {

        Jwt jwt = createToken();

        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "photo.png",
                        "image/png",
                        new byte[]{1, 2, 3}
                );

        when(memberImageService.upload(
                eq(34L), any(MultipartFile.class)
        )).thenReturn(createResponse());

        mockMvc.perform(multipart(URL)
                        .file(file)
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.imageId").value(1))
                .andExpect(jsonPath("$.data.memberId").value(34))
                .andExpect(jsonPath("$.data.imageKey")
                        .doesNotExist());

        verify(memberImageService).upload(
                eq(34L),
                any(MultipartFile.class)
        );
    }

    @Test
    @DisplayName("활성 사진 정보 조회 성공")
    void getActiveImageSuccess() throws Exception {

        Jwt jwt = createToken();

        when(memberImageService.getActiveImage(34L))
                .thenReturn(createResponse());

        mockMvc.perform(get(URL + "/active")
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imageId").value(1))
                .andExpect(jsonPath("$.data.isActive").value(true));
    }

    @Test
    @DisplayName("활성 사진 미등록 시 HTTP 404")
    void imageNotFound() throws Exception {

        Jwt jwt = createToken();

        when(memberImageService.getActiveImage(34L))
                .thenThrow(new BusinessException(
                        CommonErrorCode.NOT_FOUND
                ));

        mockMvc.perform(get(URL + "/active")
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code")
                        .value("NOT_FOUND"));
    }

    @Test
    @DisplayName("전신사진 원본 조회 성공")
    void getImageContentSuccess() throws Exception {

        Jwt jwt = createToken();

        byte[] bytes = {1, 2, 3};

        when(memberImageService.getActiveImageContent(34L))
                .thenReturn(
                        new MemberImageContent(
                                bytes,
                                "image/png"
                        )
                );

        mockMvc.perform(get(URL + "/active/content")
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(bytes))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    @DisplayName("전신사진 삭제 성공")
    void deleteImageSuccess() throws Exception {

        Jwt jwt = createToken();

        mockMvc.perform(delete(URL + "/active")
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").doesNotExist());

        verify(memberImageService)
                .deleteActiveImage(34L);
    }

    @Test
    @DisplayName("미인증 전신사진 접근 차단")
    void rejectUnauthenticatedRequests() throws Exception {

        mockMvc.perform(get(URL + "/active"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(URL + "/active/content"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete(URL + "/active"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(multipart(URL)
                        .file(new MockMultipartFile(
                                "file",
                                "photo.png",
                                "image/png",
                                new byte[]{1, 2, 3}
                        )))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(memberImageService);
    }

    @Test
    @DisplayName("다른 회원 ID 전달 시 본인 사진만 조회")
    void ignoreOtherMemberId() throws Exception {

        Jwt jwt = createToken();

        when(memberImageService.getActiveImage(34L))
                .thenReturn(createResponse());

        mockMvc.perform(get(URL + "/active")
                        .param("memberId", "999")
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memberId")
                        .value(34));

        verify(memberImageService)
                .getActiveImage(34L);

        verify(memberImageService, never())
                .getActiveImage(999L);
    }

    private Jwt createToken() {

        Jwt jwt =
                jwtTokenService.issueAccessToken(34L);

        Member member = new Member();

        member.setMemberId(34L);
        member.setRole("USER");
        member.setStatus("ACTIVE");

        when(memberDao.findById(34L))
                .thenReturn(member);

        when(accessTokenStore.isActive(
                jwt.getId(), 34L
        )).thenReturn(true);

        return jwt;
    }

    private MemberImageResponse createResponse() {

        return new MemberImageResponse(
                1L,
                34L,
                "photo.png",
                "image/png",
                3L,
                true,
                "/api/members/me/images/active/content",
                LocalDateTime.now(),
                null
        );
    }

    private String bearer(Jwt jwt) {

        return "Bearer " + jwt.getTokenValue();
    }
}