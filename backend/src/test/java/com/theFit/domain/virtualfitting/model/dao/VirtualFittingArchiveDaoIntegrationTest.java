package com.theFit.domain.virtualfitting.model.dao;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.domain.virtualfitting.model.dto.StylingReportRecord;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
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
class VirtualFittingArchiveDaoIntegrationTest {
    @Autowired
    private VirtualFittingDao fittingDao;
    @Autowired
    private StylingReportDao reportDao;
    @Autowired
    private MemberDao memberDao;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void returnsSavedCompletedItemsInStableOrderAndLoadsAllProductsInOneBatch() {
        Long memberId = createMember();
        Long imageId = insertMemberImage(memberId);
        Long topId = insertProduct("T_SHIRT", "보관 셔츠");
        Long bottomId = insertProduct("DENIM", "보관 데님");
        Long firstId = completedFitting(memberId, imageId, topId);
        Long secondId = completedFitting(memberId, imageId, bottomId);
        Long thirdId = completedFitting(memberId, imageId, topId);
        Long pendingId = insertFitting(memberId, imageId).getFittingId();
        Long deletedId = completedFitting(memberId, imageId, topId);

        saveWithTime(firstId, "2026-12-16 10:00:00");
        saveWithTime(secondId, "2026-12-16 10:00:00");
        saveWithTime(thirdId, "2026-12-15 10:00:00");
        saveWithTime(pendingId, "2026-12-16 11:00:00");
        saveWithTime(deletedId, "2026-12-16 12:00:00");
        jdbcTemplate.update("UPDATE virtual_fittings SET deleted_at = CURRENT_TIMESTAMP WHERE fitting_id = ?", deletedId);
        jdbcTemplate.update("UPDATE products SET status = 'OFF_SALE' WHERE product_id = ?", bottomId);

        List<VirtualFittingRecord> firstPage = fittingDao.findSavedFittings(memberId, 0, 2);
        List<VirtualFittingRecord> secondPage = fittingDao.findSavedFittings(memberId, 2, 2);
        List<VirtualFittingProduct> products = fittingDao.findProductsByFittingIds(
                firstPage.stream().map(VirtualFittingRecord::getFittingId).toList()
        );

        assertEquals(3L, fittingDao.countSavedFittings(memberId));
        assertEquals(List.of(secondId, firstId), firstPage.stream()
                .map(VirtualFittingRecord::getFittingId).toList());
        assertEquals(List.of(thirdId), secondPage.stream()
                .map(VirtualFittingRecord::getFittingId).toList());
        assertEquals(List.of(firstId, secondId), products.stream()
                .map(VirtualFittingProduct::getFittingId).distinct().toList());
        assertTrue(products.stream().anyMatch(product -> "OFF_SALE".equals(product.getStatus())));
        assertEquals(List.of(0, 0), products.stream()
                .map(VirtualFittingProduct::getDisplayOrder).toList());
    }

    @Test
    void saveAndUnsaveAreIdempotentAndSoftDeleteHidesTheRecord() {
        Long memberId = createMember();
        Long imageId = insertMemberImage(memberId);
        Long fittingId = completedFitting(memberId, imageId, insertProduct("T_SHIRT", "저장 상태"));

        assertEquals(1, fittingDao.markSaved(memberId, fittingId));
        var saved = fittingDao.findByMemberAndId(memberId, fittingId);
        assertTrue(saved.getIsSaved());
        assertNotNull(saved.getSavedAt());
        assertEquals(0, fittingDao.markSaved(memberId, fittingId));
        assertEquals(saved.getSavedAt(), fittingDao.findByMemberAndId(memberId, fittingId).getSavedAt());

        assertEquals(1, fittingDao.markUnsaved(memberId, fittingId));
        var unsaved = fittingDao.findByMemberAndId(memberId, fittingId);
        assertFalse(unsaved.getIsSaved());
        assertNull(unsaved.getSavedAt());
        assertEquals(0, fittingDao.markUnsaved(memberId, fittingId));

        StylingReportRecord report = new StylingReportRecord();
        report.setFittingId(fittingId);
        report.setRequestId(UUID.randomUUID().toString());
        assertEquals(1, reportDao.insert(report));
        assertEquals("PENDING", fittingDao.findActiveStylingReportStatusForUpdate(fittingId));
        assertEquals(1, reportDao.claimPending(report.getReportId(), report.getRequestId()));
        assertEquals("PROCESSING", fittingDao.findActiveStylingReportStatusForUpdate(fittingId));
        assertEquals(1, reportDao.fail(report.getReportId(), report.getRequestId(), "STYLING_REPORT_FAILED"));
        assertNull(fittingDao.findActiveStylingReportStatusForUpdate(fittingId));

        assertEquals(1, fittingDao.softDelete(memberId, fittingId));
        assertNull(fittingDao.findByMemberAndId(memberId, fittingId));
        assertEquals(0L, fittingDao.countSavedFittings(memberId));
    }

    private Long createMember() {
        Member member = new Member();
        member.setEmail(UUID.randomUUID() + "@example.com");
        member.setPassword("test-hash");
        member.setNickname("보관함 통합테스트");
        assertEquals(1, memberDao.insertMember(member));
        return member.getMemberId();
    }

    private Long insertMemberImage(Long memberId) {
        jdbcTemplate.update(
                "INSERT INTO member_images (member_id, image_key, original_filename, content_type, file_size, is_active) VALUES (?, ?, ?, ?, ?, TRUE)",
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
                "INSERT INTO products (category_id, style_id, product_name, price, stock_quantity, status) VALUES (?, ?, ?, 59000, 5, 'ON_SALE')",
                categoryId, styleId, name
        );
        Long productId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update(
                "INSERT INTO product_images (product_id, image_url, display_order) VALUES (?, ?, 0)",
                productId, "musinsa/test/" + productId + ".jpg"
        );
        return productId;
    }

    private VirtualFittingRecord insertFitting(Long memberId, Long imageId) {
        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setMemberId(memberId);
        fitting.setImageId(imageId);
        fitting.setRequestId(UUID.randomUUID().toString());
        assertEquals(1, fittingDao.insert(fitting));
        return fitting;
    }

    private Long completedFitting(Long memberId, Long imageId, Long productId) {
        VirtualFittingRecord fitting = insertFitting(memberId, imageId);
        VirtualFittingProduct product = new VirtualFittingProduct();
        product.setFittingId(fitting.getFittingId());
        product.setProductId(productId);
        product.setGarmentCategory("TOP");
        product.setDisplayOrder(0);
        assertEquals(1, fittingDao.insertProducts(List.of(product)));
        jdbcTemplate.update(
                "UPDATE virtual_fittings SET fitting_status = 'COMPLETED', result_image_key = ?, completed_at = CURRENT_TIMESTAMP WHERE fitting_id = ?",
                "virtual-fittings/" + memberId + "/" + fitting.getFittingId() + ".jpg", fitting.getFittingId()
        );
        return fitting.getFittingId();
    }

    private void saveWithTime(Long fittingId, String savedAt) {
        jdbcTemplate.update(
                "UPDATE virtual_fittings SET is_saved = TRUE, saved_at = ? WHERE fitting_id = ?",
                savedAt, fittingId
        );
    }
}
