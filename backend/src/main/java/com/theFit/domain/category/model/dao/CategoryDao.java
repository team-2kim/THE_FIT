package com.theFit.domain.category.model.dao;

import com.theFit.domain.category.model.dto.CategoryResponse;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface CategoryDao {

    List<CategoryResponse> findAll();
}