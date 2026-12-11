package com.theFit.domain.style.model.service;

import com.theFit.domain.style.model.dao.StyleDao;
import com.theFit.domain.style.model.dto.StyleResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StyleServiceImplTest {

    @Test
    @DisplayName("스타일 목록 조회 성공")
    void getStylesSuccess() {

        StyleDao dao = mock(StyleDao.class);

        when(dao.findAll()).thenReturn(
                List.of(
                        new StyleResponse(
                                1L, "베이직/미니멀", "BASIC_MINIMAL"
                        ),
                        new StyleResponse(
                                2L, "캐주얼", "CASUAL"
                        )
                )
        );

        StyleServiceImpl service =
                new StyleServiceImpl(dao);

        List<StyleResponse> response =
                service.getStyles();

        assertEquals(2, response.size());
        assertEquals("CASUAL", response.get(1).styleCode());
    }

    @Test
    @DisplayName("스타일이 없으면 빈 배열 반환")
    void getEmptyStyles() {

        StyleDao dao = mock(StyleDao.class);

        when(dao.findAll()).thenReturn(List.of());

        StyleServiceImpl service =
                new StyleServiceImpl(dao);

        assertTrue(service.getStyles().isEmpty());
    }
}