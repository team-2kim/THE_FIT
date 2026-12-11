package com.theFit.domain.category.model.service;

import com.theFit.domain.category.model.dao.CategoryDao;
import com.theFit.domain.category.model.dto.CategoryResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CategoryServiceImplTest {

    @Test
    @DisplayName("상위 및 하위 카테고리 조회 성공")
    void getCategoriesSuccess() {

        CategoryDao dao = mock(CategoryDao.class);

        CategoryServiceImpl service =
                new CategoryServiceImpl(dao);

        when(dao.findAll()).thenReturn(
                List.of(
                        new CategoryResponse(
                                1L, null, "상의", "TOP"
                        ),
                        new CategoryResponse(
                                2L, 1L, "티셔츠", "T_SHIRT"
                        )
                )
        );

        List<CategoryResponse> response =
                service.getCategories();

        assertEquals(2, response.size());
        assertNull(response.get(0).parentCategoryId());
        assertEquals(1L, response.get(1).parentCategoryId());
        assertEquals("T_SHIRT", response.get(1).categoryCode());
    }

    @Test
    @DisplayName("카테고리가 없으면 빈 배열 반환")
    void getEmptyCategories() {

        CategoryDao dao = mock(CategoryDao.class);

        when(dao.findAll()).thenReturn(List.of());

        CategoryServiceImpl service =
                new CategoryServiceImpl(dao);

        assertTrue(service.getCategories().isEmpty());
    }
}