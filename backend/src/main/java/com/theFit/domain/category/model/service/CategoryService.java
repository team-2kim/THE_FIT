package com.theFit.domain.category.model.service;

import com.theFit.domain.category.model.dto.CategoryResponse;

import java.util.List;

public interface CategoryService {

    List<CategoryResponse> getCategories();
}