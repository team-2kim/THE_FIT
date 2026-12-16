package com.theFit.domain.virtualfitting.controller;

import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingRequest;
import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.service.VirtualFittingService;
import com.theFit.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VirtualFittingControllerTest {
    private VirtualFittingService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(VirtualFittingService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new VirtualFittingController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(7L, null, List.of()));
        SecurityContextHolder.setContext(context);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void postReturnsAcceptedWithPendingReceipt() throws Exception {
        when(service.create(isNull(), any(CreateVirtualFittingRequest.class)))
                .thenReturn(new CreateVirtualFittingResponse(
                        501L, "PENDING", LocalDateTime.of(2026, 12, 16, 0, 0)
                ));

        mockMvc.perform(post("/api/virtual-fittings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productIds\":[101,205]}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.fittingId").value(501))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-16T00:00:00"));
        verify(service).create(isNull(), any(CreateVirtualFittingRequest.class));
    }

    @Test
    void getReturnsSerializedFittingStatusAndResult() throws Exception {
        when(service.get(null, 501L)).thenReturn(new VirtualFittingResponse(
                501L, "PROCESSING", List.of(), 11L,
                "/api/members/me/images/active/content?imageId=11",
                null, null, false, null, null,
                LocalDateTime.of(2026, 12, 16, 0, 0), null
        ));

        mockMvc.perform(get("/api/virtual-fittings/501"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("PROCESSING"))
                .andExpect(jsonPath("$.data.originalImageId").value(11))
                .andExpect(jsonPath("$.data.resultImageUrl").doesNotExist());
    }

    @Test
    void requestValidationRejectsEmptyProductIds() throws Exception {
        mockMvc.perform(post("/api/virtual-fittings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        verifyNoInteractions(service);
    }
}
