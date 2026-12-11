package com.theFit.domain.category.controller;

import com.theFit.domain.category.model.dto.CategoryResponse;
import com.theFit.domain.category.model.service.CategoryService;
import com.theFit.global.response.ApiResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<CategoryResponse>>>
    getCategories() {

        return ResponseEntity.ok(
                ApiResponse.success(
                        categoryService.getCategories()
                )
        );
    }
}