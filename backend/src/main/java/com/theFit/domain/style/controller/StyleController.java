package com.theFit.domain.style.controller;

import com.theFit.domain.style.model.dto.StyleResponse;
import com.theFit.domain.style.model.service.StyleService;
import com.theFit.global.response.ApiResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/styles")
@RequiredArgsConstructor
public class StyleController {

    private final StyleService styleService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<StyleResponse>>>
    getStyles() {

        return ResponseEntity.ok(
                ApiResponse.success(
                        styleService.getStyles()
                )
        );
    }
}