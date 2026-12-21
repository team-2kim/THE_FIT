package com.theFit.domain.product.model.dao;

import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductOption;
import com.theFit.domain.product.model.dto.VirtualFittingProductCandidate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ProductOptionDaoIntegrationTest {

    @Autowired
    private ProductDao productDao;

    @Autowired
    private ProductOptionDao productOptionDao;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void aggregatesOnlyActiveStockWithoutMultiplyingForImagesOrOptions() {
        String productName = "상품옵션 통합 테스트 " + UUID.randomUUID();
        Long productId = insertProduct(productName, 999);
        Long productWithoutOptionsId = insertProduct(
                "옵션 미등록 상품 " + UUID.randomUUID(),
                456
        );
        Long productWithInactiveOptionId = insertProduct(
                "비활성 옵션 상품 " + UUID.randomUUID(),
                789
        );
        String largeStockProductName = "대량 옵션 재고 상품 " + UUID.randomUUID();
        Long largeStockProductId = insertProduct(largeStockProductName, 1);
        insertOption(productWithInactiveOptionId, "FREE", 789, false, 0);
        insertOption(largeStockProductId, "S", 2_000_000_000, true, 0);
        insertOption(largeStockProductId, "M", 2_000_000_000, true, 1);

        jdbcTemplate.update(
                "INSERT INTO product_images (product_id, image_url, display_order) VALUES (?, ?, 0), (?, ?, 1)",
                productId, "https://example.com/main.jpg",
                productId, "https://example.com/detail.jpg"
        );

        Long inactiveOptionId = insertOption(productId, "XL", 100, false, 0);
        Long firstOrderOptionId = insertOption(productId, "M", 4, true, 1);
        Long sameOrderOptionId = insertOption(productId, "L", 0, true, 1);
        Long lastOrderOptionId = insertOption(productId, "230", 6, true, 2);

        List<ProductOption> options = productOptionDao.findActiveOptionsByProductId(productId);

        assertEquals(List.of(firstOrderOptionId, sameOrderOptionId, lastOrderOptionId),
                options.stream().map(ProductOption::getProductOptionId).toList());
        assertEquals(List.of("M", "L", "230"),
                options.stream().map(ProductOption::getSize).toList());
        assertEquals(6, options.get(2).getStockQuantity());
        assertFalse(options.stream().anyMatch(option ->
                option.getProductOptionId().equals(inactiveOptionId)));

        ProductSearchRequest request = new ProductSearchRequest(
                productName, null, null, "new", 1, 100
        );
        List<ProductResponse> products = productDao.findProducts(request);

        assertEquals(1, products.size());
        assertEquals(10L, products.getFirst().getStockQuantity());
        assertEquals(productId, products.getFirst().getProductId());

        ProductResponse detail = productDao.findById(productId);
        assertNotNull(detail);
        assertEquals(10L, detail.getStockQuantity());

        List<VirtualFittingProductCandidate> fittingCandidates =
                productDao.findVirtualFittingCandidates(List.of(productId));
        assertEquals(1, fittingCandidates.size());
        assertEquals(10L, fittingCandidates.getFirst().getStockQuantity());

        ProductResponse withoutOptions = productDao.findById(productWithoutOptionsId);
        assertNotNull(withoutOptions);
        assertEquals(0L, withoutOptions.getStockQuantity());
        assertTrue(productOptionDao.findActiveOptionsByProductId(productWithoutOptionsId).isEmpty());
        assertEquals(0L, productDao.findVirtualFittingCandidates(
                List.of(productWithoutOptionsId)
        ).getFirst().getStockQuantity());

        ProductResponse withInactiveOption = productDao.findById(productWithInactiveOptionId);
        assertNotNull(withInactiveOption);
        assertEquals(0L, withInactiveOption.getStockQuantity());
        assertTrue(productOptionDao.findActiveOptionsByProductId(productWithInactiveOptionId).isEmpty());

        ProductResponse withLargeStock = productDao.findProducts(new ProductSearchRequest(
                largeStockProductName, null, null, "new", 1, 100
        )).getFirst();
        assertEquals(4_000_000_000L, withLargeStock.getStockQuantity());
    }

    private Long insertProduct(String productName, int legacyStockQuantity) {
        jdbcTemplate.update(
                "INSERT INTO products (category_id, style_id, product_name, price, stock_quantity, status) " +
                        "SELECT category.category_id, style.style_id, ?, 39000, ?, 'ON_SALE' " +
                        "FROM categories category " +
                        "JOIN styles style ON style.style_code = 'BASIC_MINIMAL' " +
                        "WHERE category.category_code = 'T_SHIRT'",
                productName, legacyStockQuantity
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long insertOption(
            Long productId,
            String size,
            int stockQuantity,
            boolean active,
            int displayOrder
    ) {
        jdbcTemplate.update(
                "INSERT INTO product_options " +
                        "(product_id, color, size, stock_quantity, is_active, display_order) " +
                        "VALUES (?, 'DEFAULT', ?, ?, ?, ?)",
                productId, size, stockQuantity, active, displayOrder
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
