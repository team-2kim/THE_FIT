package com.theFit.domain.style.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class StyleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("비회원 스타일 목록 조회 성공")
    void getStylesWithoutAuthentication() throws Exception {

        mockMvc.perform(get("/api/styles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[*].styleCode",
                        hasItems(
                                "BASIC_MINIMAL",
                                "CASUAL",
                                "STREET",
                                "CLASSIC_FORMAL",
                                "SPORTY",
                                "FEMININE"
                        )));
    }
}