package com.theFit.domain.style.model.service;

import com.theFit.domain.style.model.dto.StyleResponse;

import java.util.List;

public interface StyleService {

    List<StyleResponse> getStyles();
}