package com.theFit.domain.product.model.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.apache.ibatis.reflection.SystemMetaObject;

import static org.junit.jupiter.api.Assertions.*;

class ProductSearchRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {

        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    @DisplayName("검색 조건 기본값 확인")
    void defaultValues() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        null, null, null,
                        null, null, null
                );

        assertEquals("new", request.sort());
        assertEquals(1, request.page());
        assertEquals(100, request.size());
        assertEquals(0L, request.offset());
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("페이지 Offset 계산")
    void calculateOffset() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        null, null, null,
                        "new", 3, 20
                );

        assertEquals(40L, request.offset());
    }

    @Test
    @DisplayName("잘못된 정렬 조건 거절")
    void invalidSort() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        null, null, null,
                        "invalid", 1, 20
                );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("잘못된 카테고리 ID 거절")
    void invalidCategoryId() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        null, -1L, null,
                        "new", 1, 20
                );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("페이지 최대 조회 개수 초과 거절")
    void invalidSize() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        null, null, null,
                        "new", 1, 101
                );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("검색어 앞뒤 공백 제거")
    void trimKeyword() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        "  셔츠  ", null, null,
                        "new", 1, 20
                );

        assertEquals("셔츠", request.q());
    }

    @Test
    @DisplayName("LIKE 특수문자를 일반 문자로 처리")
    void escapeSearchPattern() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        "50%_OFF!", null, null,
                        "new", 1, 20
                );

        assertEquals(
                "%50!%!_OFF!!%",
                request.searchPattern()
        );
    }

    @Test
    @DisplayName("MyBatis 내부 계산 프로퍼티 접근 검증")
    void myBatisPropertyAccess() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        "셔츠", null, null,
                        "new", 2, 20
                );

        var metaObject =
                SystemMetaObject.forObject(request);

        assertEquals(
                20L,
                metaObject.getValue("offset")
        );

        assertEquals(
                "%셔츠%",
                metaObject.getValue("searchPattern")
        );
    }
}