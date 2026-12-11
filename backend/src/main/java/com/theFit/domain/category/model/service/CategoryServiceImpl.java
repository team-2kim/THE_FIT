package com.theFit.domain.category.model.service;

import com.theFit.domain.category.model.dao.CategoryDao;
import com.theFit.domain.category.model.dto.CategoryResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryDao categoryDao;

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getCategories() {

        return categoryDao.findAll();
    }
}