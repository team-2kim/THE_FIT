package com.theFit.domain.virtualfitting.model.dao;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dto.VirtualFittingProductCandidate;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class VirtualFittingDaoIntegrationTest {
    @Autowired
    private VirtualFittingDao virtualFittingDao;
    @Autowired
    private MemberDao memberDao;
    @Autowired
    private ProductDao productDao;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private SqlSessionTemplate sqlSessionTemplate;

    @Test
    void persistsRequestAndOrderedProductsAndReadsOffSaleHistory() {
        Long memberId = createMember();
        Long imageId = insertMemberImage(memberId);
        Long topId = insertProduct("T_SHIRT", "테스트 셔츠");
        Long bottomId = insertProduct("DENIM", "테스트 데님");

        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setMemberId(memberId);
        fitting.setImageId(imageId);
        fitting.setRequestId(UUID.randomUUID().toString());
        assertEquals(1, virtualFittingDao.insert(fitting));
        assertNotNull(fitting.getFittingId());

        VirtualFittingProduct top = fittingProduct(fitting.getFittingId(), topId, "TOP", 0);
        VirtualFittingProduct bottom = fittingProduct(fitting.getFittingId(), bottomId, "BOTTOM", 1);
        assertEquals(2, virtualFittingDao.insertProducts(List.of(top, bottom)));

        List<VirtualFittingProduct> saved =
                virtualFittingDao.findProductsByFittingId(fitting.getFittingId());
        assertEquals(List.of(topId, bottomId), saved.stream()
                .map(VirtualFittingProduct::getProductId).toList());
        assertEquals(List.of(0, 1), saved.stream()
                .map(VirtualFittingProduct::getDisplayOrder).toList());

        jdbcTemplate.update("UPDATE products SET status = 'OFF_SALE' WHERE product_id = ?", topId);
        sqlSessionTemplate.clearCache();
        List<VirtualFittingProduct> history =
                virtualFittingDao.findProductsByFittingId(fitting.getFittingId());
        assertEquals(2, history.size());
        assertEquals("테스트 셔츠", history.getFirst().getProductName());
        assertEquals("OFF_SALE", history.getFirst().getStatus());

        assertEquals(1, virtualFittingDao.claimPending(fitting.getFittingId()));
        assertEquals(0, virtualFittingDao.claimPending(fitting.getFittingId()));
        assertEquals(1, virtualFittingDao.markCompleted(
                fitting.getFittingId(), "virtual-fittings/1/result.jpg", "VTO_V1"));
        assertEquals("COMPLETED", virtualFittingDao.findByMemberAndId(
                memberId, fitting.getFittingId()).getStatus());
    }

    @Test
    void productCandidateQueryReturnsRepresentativeImageAndCategoryInOneBatch() {
        Long productId = insertProduct("T_SHIRT", "대표 이미지 테스트");
        jdbcTemplate.update(
                "INSERT INTO product_images (product_id, image_url, display_order) VALUES (?, ?, 0)",
                productId, "musinsa/test/representative.jpg"
        );

        List<VirtualFittingProductCandidate> candidates =
                productDao.findVirtualFittingCandidates(List.of(productId));

        assertEquals(1, candidates.size());
        assertEquals("T_SHIRT", candidates.getFirst().getCategoryCode());
        assertEquals("musinsa/test/representative.jpg", candidates.getFirst().getImageKey());
        assertEquals("ON_SALE", candidates.getFirst().getStatus());
    }

    @Test
    void recoveryKeepsOldPendingRequestsAndFailsOnlyStaleProcessingRequests() {
        Long pendingMember = createMember();
        VirtualFittingRecord pending = insertFitting(
                pendingMember,
                insertMemberImage(pendingMember)
        );
        jdbcTemplate.update(
                "UPDATE virtual_fittings SET updated_at = '2000-01-01 00:00:00' WHERE fitting_id = ?",
                pending.getFittingId()
        );

        Long processingMember = createMember();
        VirtualFittingRecord processing = insertFitting(
                processingMember,
                insertMemberImage(processingMember)
        );
        assertEquals(1, virtualFittingDao.claimPending(processing.getFittingId()));
        jdbcTemplate.update(
                "UPDATE virtual_fittings SET updated_at = '2000-01-01 00:00:00' WHERE fitting_id = ?",
                processing.getFittingId()
        );

        assertEquals(1, virtualFittingDao.markStaleFailed(
                20, "FITTING_PROCESS_INTERRUPTED"));
        assertEquals("PENDING", virtualFittingDao.findById(pending.getFittingId()).getStatus());
        VirtualFittingRecord failed = virtualFittingDao.findById(processing.getFittingId());
        assertEquals("FAILED", failed.getStatus());
        assertEquals("FITTING_PROCESS_INTERRUPTED", failed.getErrorCode());
    }

    @Test
    void admissionGateSerializesActiveCountAndFindsNewPendingRequest() {
        Long memberId = createMember();
        Long imageId = insertMemberImage(memberId);
        int activeBeforeInsert = virtualFittingDao.countActiveFittings();

        assertNotNull(virtualFittingDao.lockAdmissionGate());
        insertFitting(memberId, imageId);

        assertEquals(activeBeforeInsert + 1, virtualFittingDao.countActiveFittings());
    }

    private Long createMember() {
        Member member = new Member();
        member.setEmail(UUID.randomUUID() + "@example.com");
        member.setPassword("test-hash");
        member.setNickname("피팅통합테스트");
        assertEquals(1, memberDao.insertMember(member));
        return member.getMemberId();
    }

    private Long insertMemberImage(Long memberId) {
        jdbcTemplate.update(
                "INSERT INTO member_images (member_id, image_key, original_filename, content_type, file_size, is_active) " +
                        "VALUES (?, ?, ?, ?, ?, TRUE)",
                memberId, UUID.randomUUID() + ".jpg", "person.jpg", "image/jpeg", 100L
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long insertProduct(String categoryCode, String name) {
        Long categoryId = jdbcTemplate.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = ?", Long.class, categoryCode
        );
        Long styleId = jdbcTemplate.queryForObject(
                "SELECT style_id FROM styles WHERE style_code = 'BASIC_MINIMAL'", Long.class
        );
        jdbcTemplate.update(
                "INSERT INTO products (category_id, style_id, product_name, price, stock_quantity, status) " +
                        "VALUES (?, ?, ?, ?, 5, 'ON_SALE')",
                categoryId, styleId, name, 59000
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private VirtualFittingRecord insertFitting(Long memberId, Long imageId) {
        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setMemberId(memberId);
        fitting.setImageId(imageId);
        fitting.setRequestId(UUID.randomUUID().toString());
        assertEquals(1, virtualFittingDao.insert(fitting));
        return fitting;
    }

    private VirtualFittingProduct fittingProduct(
            Long fittingId, Long productId, String category, int displayOrder
    ) {
        VirtualFittingProduct product = new VirtualFittingProduct();
        product.setFittingId(fittingId);
        product.setProductId(productId);
        product.setGarmentCategory(category);
        product.setDisplayOrder(displayOrder);
        return product;
    }
}
