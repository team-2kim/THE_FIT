package com.theFit.domain.style.model.dao;

import com.theFit.domain.style.model.dto.StyleResponse;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface StyleDao {

    List<StyleResponse> findAll();
}