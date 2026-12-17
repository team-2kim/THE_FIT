package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.domain.virtualfitting.storage.VirtualFittingResultStorage;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VirtualFittingArchiveServiceImplTest {
    private VirtualFittingDao dao;
    private ProductImageService productImageService;
    private VirtualFittingResultStorage resultStorage;
    private VirtualFittingArchiveServiceImpl service;

    @BeforeEach
    void setUp() {
        dao = mock(VirtualFittingDao.class);
        productImageService = mock(ProductImageService.class);
        resultStorage = mock(VirtualFittingResultStorage.class);
        service = new VirtualFittingArchiveServiceImpl(dao, productImageService, resultStorage);
    }

    @Test
    void savesCompletedResultAndReturnsDatabaseTimestamp() {
        LocalDateTime savedAt = LocalDateTime.parse("2026-12-16T10:00:00");
        when(dao.findByMemberAndIdForUpdate(7L, 501L))
                .thenReturn(fitting("COMPLETED", false, null), fitting("COMPLETED", true, savedAt));
        when(dao.markSaved(7L, 501L)).thenReturn(1);

        var response = service.save(7L, 501L);

        assertTrue(response.isSaved());
        assertEquals(savedAt, response.savedAt());
        verify(dao).markSaved(7L, 501L);
    }

    @Test
    void savingAlreadySavedResultDoesNotChangeSavedAt() {
        LocalDateTime savedAt = LocalDateTime.parse("2026-12-16T10:00:00");
        when(dao.findByMemberAndIdForUpdate(7L, 501L))
                .thenReturn(fitting("COMPLETED", true, savedAt));

        var response = service.save(7L, 501L);

        assertEquals(savedAt, response.savedAt());
        verify(dao, never()).markSaved(anyLong(), anyLong());
    }

    @Test
    void refusesToSaveIncompleteOrForeignResult() {
        when(dao.findByMemberAndIdForUpdate(7L, 501L))
                .thenReturn(fitting("PROCESSING", false, null));
        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_SAVE_NOT_COMPLETED,
                () -> service.save(7L, 501L));

        when(dao.findByMemberAndIdForUpdate(9L, 501L)).thenReturn(null);
        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND,
                () -> service.save(9L, 501L));
    }

    @Test
    void unsaveIsIdempotentAndClearsSavedTimestamp() {
        when(dao.findByMemberAndIdForUpdate(7L, 501L)).thenReturn(
                fitting("COMPLETED", true, LocalDateTime.parse("2026-12-16T10:00:00")),
                fitting("COMPLETED", false, null),
                fitting("COMPLETED", false, null)
        );
        when(dao.markUnsaved(7L, 501L)).thenReturn(1);

        var first = service.unsave(7L, 501L);
        var second = service.unsave(7L, 501L);

        assertFalse(first.isSaved());
        assertNull(first.savedAt());
        assertFalse(second.isSaved());
        assertNull(second.savedAt());
        verify(dao, times(1)).markUnsaved(7L, 501L);
    }

    @Test
    void savedPageUsesOneBatchProductQueryAndPresignsResultImages() {
        VirtualFittingRecord first = fitting("COMPLETED", true,
                LocalDateTime.parse("2026-12-16T10:00:00"));
        first.setFittingId(501L);
        first.setResultImageKey("virtual-fittings/7/501.jpg");
        VirtualFittingRecord second = fitting("COMPLETED", true,
                LocalDateTime.parse("2026-12-15T10:00:00"));
        second.setFittingId(502L);
        second.setResultImageKey("virtual-fittings/7/502.jpg");
        when(dao.findSavedFittings(7L, 2L, 2)).thenReturn(List.of(first, second));
        when(dao.countSavedFittings(7L)).thenReturn(3L);
        when(dao.findProductsByFittingIds(List.of(501L, 502L))).thenReturn(List.of(
                product(501L, 101L, 0), product(502L, 205L, 0)
        ));
        when(productImageService.resolveImageUrl(anyString())).thenReturn("https://product.test/img.jpg");
        when(resultStorage.createPresignedUrl(anyString())).thenReturn("https://result.test/fitting.jpg");

        var page = service.getSaved(7L, 2, 2);

        assertEquals(2, page.page());
        assertEquals(2, page.size());
        assertEquals(3L, page.totalElements());
        assertEquals(2, page.totalPages());
        assertEquals(List.of(501L, 502L), page.items().stream()
                .map(item -> item.fittingId()).toList());
        assertEquals(101L, page.items().getFirst().products().getFirst().productId());
        assertEquals("https://result.test/fitting.jpg", page.items().getFirst().resultImageUrl());
        verify(dao, times(1)).findProductsByFittingIds(List.of(501L, 502L));
        verify(dao, never()).findProductsByFittingId(anyLong());
        verify(resultStorage, times(2)).createPresignedUrl(anyString());
    }

    @Test
    void refusesInvalidPageAndDoesNotDeleteActiveWork() {
        assertCode(CommonErrorCode.INVALID_INPUT, () -> service.getSaved(7L, 0, 20));

        when(dao.findByMemberAndIdForUpdate(7L, 501L))
                .thenReturn(fitting("PROCESSING", false, null));
        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_DELETE_IN_PROGRESS,
                () -> service.delete(7L, 501L));

        when(dao.findByMemberAndIdForUpdate(7L, 502L))
                .thenReturn(fitting("COMPLETED", false, null));
        when(dao.findActiveStylingReportStatusForUpdate(502L)).thenReturn("PROCESSING");
        assertCode(VirtualFittingErrorCode.STYLING_REPORT_IN_PROGRESS,
                () -> service.delete(7L, 502L));
        verify(dao, never()).softDelete(anyLong(), anyLong());
    }

    @Test
    void deletesCompletedResultSoftlyWithoutRemovingS3Object() {
        when(dao.findByMemberAndIdForUpdate(7L, 501L))
                .thenReturn(fitting("COMPLETED", true, LocalDateTime.now()));
        when(dao.findActiveStylingReportStatusForUpdate(501L)).thenReturn(null);
        when(dao.softDelete(7L, 501L)).thenReturn(1);

        assertDoesNotThrow(() -> service.delete(7L, 501L));

        verify(dao).softDelete(7L, 501L);
        verifyNoInteractions(resultStorage);
    }

    private VirtualFittingRecord fitting(String status, boolean saved, LocalDateTime savedAt) {
        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setFittingId(501L);
        fitting.setMemberId(7L);
        fitting.setStatus(status);
        fitting.setIsSaved(saved);
        fitting.setSavedAt(savedAt);
        return fitting;
    }

    private VirtualFittingProduct product(Long fittingId, Long productId, int order) {
        VirtualFittingProduct product = new VirtualFittingProduct();
        product.setFittingId(fittingId);
        product.setProductId(productId);
        product.setProductName("테스트 상품 " + productId);
        product.setPrice(59000);
        product.setImageKey("musinsa/test/" + productId + ".jpg");
        product.setGarmentCategory("TOP");
        product.setDisplayOrder(order);
        return product;
    }

    private void assertCode(ErrorCode expected, Runnable action) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expected, exception.getErrorCode());
    }
}
