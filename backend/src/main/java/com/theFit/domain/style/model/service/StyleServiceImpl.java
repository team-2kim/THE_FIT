package com.theFit.domain.style.model.service;

import com.theFit.domain.style.model.dao.StyleDao;
import com.theFit.domain.style.model.dto.StyleResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class StyleServiceImpl implements StyleService {

    private final StyleDao styleDao;

    @Override
    @Transactional(readOnly = true)
    public List<StyleResponse> getStyles() {

        return styleDao.findAll();
    }
}