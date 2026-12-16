package com.theFit.domain.virtualfitting.controller;

import com.theFit.domain.virtualfitting.model.dto.StylingReportCreateResponse;
import com.theFit.domain.virtualfitting.model.dto.StylingReportResponse;
import com.theFit.domain.virtualfitting.model.service.StylingReportService;
import com.theFit.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StylingReportControllerTest {
    private StylingReportService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(StylingReportService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new StylingReportController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(7L, null));
        SecurityContextHolder.setContext(context);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void postReturnsAcceptedForNewAsyncRequestAndOkForCachedReport() throws Exception {
        when(service.create(null, 501L)).thenReturn(new StylingReportCreateResponse(
                501L, "PENDING", "request-1", LocalDateTime.parse("2026-12-16T10:00:00")
        )).thenReturn(new StylingReportCreateResponse(
                501L, "COMPLETED", "request-1", LocalDateTime.parse("2026-12-16T10:00:00")
        ));

        mockMvc.perform(post("/api/virtual-fittings/501/styling-report"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        mockMvc.perform(post("/api/virtual-fittings/501/styling-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    void getReturnsFailedStateAsSuccessfulHttpResponse() throws Exception {
        when(service.get(null, 501L)).thenReturn(new StylingReportResponse(
                501L, "FAILED", null, null, null, null, null, null, null,
                "STYLING_REPORT_TIMEOUT", LocalDateTime.parse("2026-12-16T10:00:00"),
                LocalDateTime.parse("2026-12-16T10:01:00")
        ));

        mockMvc.perform(get("/api/virtual-fittings/501/styling-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.errorCode").value("STYLING_REPORT_TIMEOUT"));
    }
}
