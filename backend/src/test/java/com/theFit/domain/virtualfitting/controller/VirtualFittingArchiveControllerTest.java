package com.theFit.domain.virtualfitting.controller;

import com.theFit.domain.virtualfitting.model.dto.SavedVirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingArchivePageResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingSaveResponse;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.domain.virtualfitting.model.service.VirtualFittingArchiveService;
import com.theFit.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

class VirtualFittingArchiveControllerTest {
    private VirtualFittingArchiveService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(VirtualFittingArchiveService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new VirtualFittingArchiveController(service))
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
    void putSaveAndDeleteSaveReturnIdempotentStateShape() throws Exception {
        when(service.save(null, 501L)).thenReturn(new VirtualFittingSaveResponse(
                501L, true, LocalDateTime.parse("2026-12-16T10:00:00")
        ));
        when(service.unsave(null, 501L)).thenReturn(new VirtualFittingSaveResponse(
                501L, false, null
        ));

        mockMvc.perform(put("/api/virtual-fittings/501/save"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fittingId").value(501))
                .andExpect(jsonPath("$.data.isSaved").value(true))
                .andExpect(jsonPath("$.data.savedAt").value("2026-12-16T10:00:00"));
        mockMvc.perform(delete("/api/virtual-fittings/501/save"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isSaved").value(false));
    }

    @Test
    void savedRouteReturnsPagedItemsAndDeleteUsesSuccessEnvelope() throws Exception {
        var product = new VirtualFittingResponse.Product(
                101L, "베이직 셔츠", 59000, "https://product.test/image.jpg", GarmentCategory.TOP, 0
        );
        var item = new SavedVirtualFittingResponse(
                501L, "COMPLETED", List.of(product), "https://result.test/image.jpg", "VTO_V1",
                true, LocalDateTime.parse("2026-12-16T10:00:00"),
                LocalDateTime.parse("2026-12-16T09:59:00"),
                LocalDateTime.parse("2026-12-16T10:00:00")
        );
        when(service.getSaved(null, 2, 5)).thenReturn(
                new VirtualFittingArchivePageResponse(List.of(item), 2, 5, 6, 2)
        );

        mockMvc.perform(get("/api/virtual-fittings/saved").param("page", "2").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(6))
                .andExpect(jsonPath("$.data.items[0].isSaved").value(true))
                .andExpect(jsonPath("$.data.items[0].products[0].garmentCategory").value("TOP"));

        mockMvc.perform(delete("/api/virtual-fittings/501"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").doesNotExist());
    }
}
