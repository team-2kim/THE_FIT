package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.bodyprofile.model.dao.BodyProfileDao;
import com.theFit.domain.bodyprofile.model.dto.BodyProfile;
import com.theFit.domain.memberimage.model.dao.MemberImageDao;
import com.theFit.domain.memberimage.model.dto.MemberImage;
import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dto.VirtualFittingProductCandidate;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingRequest;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRequestItem;
import com.theFit.domain.virtualfitting.storage.VirtualFittingResultStorage;
import com.theFit.domain.virtualfitting.storage.VirtualFittingImageStorage;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VirtualFittingServiceImplTest {
    private MemberImageDao memberImageDao;
    private ProductDao productDao;
    private VirtualFittingDao fittingDao;
    private ProductImageService productImageService;
    private VirtualFittingResultStorage resultStorage;
    private VirtualFittingImageStorage productImageStorage;
    private VirtualFittingServiceImpl service;
    private BodyProfileDao bodyProfileDao;

    @BeforeEach
    void setUp() {
        memberImageDao = mock(MemberImageDao.class);
        productDao = mock(ProductDao.class);
        fittingDao = mock(VirtualFittingDao.class);
        productImageService = mock(ProductImageService.class);
        resultStorage = mock(VirtualFittingResultStorage.class);
        productImageStorage = mock(VirtualFittingImageStorage.class);
        bodyProfileDao = mock(BodyProfileDao.class);
        service = new VirtualFittingServiceImpl(
                memberImageDao,
                productDao,
                fittingDao,
                new GarmentCategoryMapper(),
                new GarmentCombinationValidator(),
                productImageService,
                productImageStorage,
                resultStorage,
                bodyProfileDao,
                JsonMapper.builder().build()
        );
        when(memberImageDao.lockActiveMember(7L)).thenReturn(7L);
        when(memberImageDao.findActiveImage(7L)).thenReturn(personImage(11L));
        when(fittingDao.findActiveRequestItems(7L)).thenReturn(List.of());
        when(fittingDao.lockAdmissionGate()).thenReturn(1L);
        when(fittingDao.countActiveFittings()).thenReturn(0);
        when(fittingDao.insert(any(VirtualFittingRecord.class))).thenAnswer(invocation -> {
            ((VirtualFittingRecord) invocation.getArgument(0)).setFittingId(501L);
            return 1;
        });
        when(fittingDao.insertProducts(anyList())).thenAnswer(invocation ->
                ((List<?>) invocation.getArgument(0)).size());
        when(fittingDao.findById(501L)).thenReturn(record(501L, 7L, 11L, "PENDING"));
    }

    @Test
    void createsSingleProductAndSavesOrderZero() {
        when(productDao.findVirtualFittingCandidates(List.of(101L)))
                .thenReturn(List.of(candidate(101L, "T_SHIRT")));

        var response = service.create(7L, new CreateVirtualFittingRequest(List.of(101L)));

        assertEquals(501L, response.fittingId());
        assertEquals("PENDING", response.status());
        var products = capturedProducts();
        assertEquals(1, products.size());
        assertEquals(0, products.getFirst().getDisplayOrder());
        assertEquals("TOP", products.getFirst().getGarmentCategory());
    }

    @Test
    void createsFittingWithSampleWhenNoPhotoExists() {
        when(memberImageDao.findActiveImage(7L)).thenReturn(null);
        BodyProfile profile = new BodyProfile();
        profile.setAnalysisStatus("COMPLETED");
        profile.setBodyType("WAVE");
        when(bodyProfileDao.findByMemberId(7L)).thenReturn(profile);
        when(productDao.findVirtualFittingCandidates(List.of(101L)))
                .thenReturn(List.of(candidate(101L, "T_SHIRT")));

        service.create(7L, new CreateVirtualFittingRequest(List.of(101L)));

        var captured = org.mockito.ArgumentCaptor.forClass(VirtualFittingRecord.class);
        verify(fittingDao).insert(captured.capture());
        assertNull(captured.getValue().getImageId());
        assertEquals("WAVE", captured.getValue().getSampleBodyType());
    }

    @Test
    void differentSampleTypesAreNotTreatedAsDuplicateRequests() {
        when(memberImageDao.findActiveImage(7L)).thenReturn(null);
        BodyProfile profile = new BodyProfile();
        profile.setAnalysisStatus("COMPLETED");
        profile.setBodyType("WAVE");
        when(bodyProfileDao.findByMemberId(7L)).thenReturn(profile);
        when(productDao.findVirtualFittingCandidates(List.of(101L)))
                .thenReturn(List.of(candidate(101L, "T_SHIRT")));
        VirtualFittingRequestItem existing = new VirtualFittingRequestItem();
        existing.setFittingId(400L);
        existing.setSampleBodyType("STRAIGHT");
        existing.setProductId(101L);
        existing.setStatus("PROCESSING");
        when(fittingDao.findActiveRequestItems(7L)).thenReturn(List.of(existing));

        assertEquals(501L, service.create(7L, new CreateVirtualFittingRequest(List.of(101L))).fittingId());
        existing.setSampleBodyType("WAVE");
        assertEquals(400L, service.create(7L, new CreateVirtualFittingRequest(List.of(101L))).fittingId());
        verify(fittingDao, times(1)).insert(any());
    }

    @Test
    void returnsRecordedSampleAsOriginalImage() {
        var fitting = record(501L, 7L, null, "PENDING");
        fitting.setSampleBodyType("NATURAL");
        when(fittingDao.findByMemberAndId(7L, 501L)).thenReturn(fitting);

        var response = service.get(7L, 501L);

        assertNull(response.originalImageId());
        assertEquals("/images/natural-model.png", response.originalImageUrl());
        verify(memberImageDao, never()).findActiveImageById(anyLong(), any());
    }

    @Test
    void createsMultipleProductsInRequestOrder() {
        when(productDao.findVirtualFittingCandidates(List.of(101L, 205L)))
                .thenReturn(List.of(candidate(205L, "DENIM"), candidate(101L, "T_SHIRT")));

        service.create(7L, new CreateVirtualFittingRequest(List.of(101L, 205L)));

        List<VirtualFittingProduct> products = capturedProducts();
        assertEquals(List.of(101L, 205L), products.stream()
                .map(VirtualFittingProduct::getProductId).toList());
        assertEquals(List.of(0, 1), products.stream()
                .map(VirtualFittingProduct::getDisplayOrder).toList());
    }

    @Test
    void rejectsEmptyProductList() {
        assertCode(CommonErrorCode.INVALID_INPUT,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of())));
    }

    @Test
    void rejectsDuplicateProductIds() {
        assertCode(VirtualFittingErrorCode.INVALID_GARMENT_COMBINATION,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L, 101L))));
        verifyNoInteractions(productDao);
    }

    @Test
    void rejectsMoreThanFourProducts() {
        assertCode(VirtualFittingErrorCode.INVALID_GARMENT_COMBINATION,
                () -> service.create(7L, new CreateVirtualFittingRequest(
                        List.of(1L, 2L, 3L, 4L, 5L))));
    }

    @Test
    void rejectsNonPositiveAndNullProductIds() {
        assertCode(VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(0L))));
        List<Long> withNull = new ArrayList<>();
        withNull.add(null);
        assertCode(VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST,
                () -> service.create(7L, new CreateVirtualFittingRequest(withNull)));
    }

    @Test
    void rejectsMissingActiveBodyPhoto() {
        when(memberImageDao.findActiveImage(7L)).thenReturn(null);
        assertCode(VirtualFittingErrorCode.MEMBER_IMAGE_NOT_FOUND,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L))));
        verifyNoInteractions(productDao);
    }

    @Test
    void rejectsMissingProduct() {
        when(productDao.findVirtualFittingCandidates(List.of(101L))).thenReturn(List.of());
        assertCode(VirtualFittingErrorCode.PRODUCT_NOT_FOUND,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L))));
    }

    @Test
    void rejectsOffSaleAndOutOfStockProducts() {
        var offSale = candidate(101L, "T_SHIRT");
        offSale.setStatus("OFF_SALE");
        when(productDao.findVirtualFittingCandidates(List.of(101L))).thenReturn(List.of(offSale));
        assertCode(VirtualFittingErrorCode.PRODUCT_NOT_ON_SALE,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L))));

        var soldOut = candidate(101L, "T_SHIRT");
        soldOut.setStockQuantity(0L);
        when(productDao.findVirtualFittingCandidates(List.of(101L))).thenReturn(List.of(soldOut));
        assertCode(VirtualFittingErrorCode.PRODUCT_OUT_OF_STOCK,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L))));
    }

    @Test
    void rejectsMissingRepresentativeImage() {
        var product = candidate(101L, "T_SHIRT");
        product.setImageKey(null);
        when(productDao.findVirtualFittingCandidates(List.of(101L))).thenReturn(List.of(product));
        assertCode(VirtualFittingErrorCode.PRODUCT_IMAGE_NOT_FOUND,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L))));
    }

    @Test
    void rejectsUnsupportedCategoryAndDressTopCombination() {
        when(productDao.findVirtualFittingCandidates(List.of(101L)))
                .thenReturn(List.of(candidate(101L, "DRESS_SKIRT")));
        assertCode(VirtualFittingErrorCode.UNSUPPORTED_GARMENT_CATEGORY,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L))));

        when(productDao.findVirtualFittingCandidates(List.of(101L, 205L))).thenReturn(List.of(
                candidate(101L, "DRESS"), candidate(205L, "T_SHIRT")));
        assertCode(VirtualFittingErrorCode.INVALID_GARMENT_COMBINATION,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L, 205L))));
    }

    @Test
    void sameInFlightCombinationReturnsExistingFitting() {
        VirtualFittingRequestItem existing = new VirtualFittingRequestItem();
        existing.setFittingId(400L);
        existing.setImageId(11L);
        existing.setProductId(101L);
        existing.setDisplayOrder(0);
        existing.setStatus("PROCESSING");
        existing.setCreatedAt(LocalDateTime.of(2026, 12, 16, 0, 0));
        when(productDao.findVirtualFittingCandidates(List.of(101L)))
                .thenReturn(List.of(candidate(101L, "T_SHIRT")));
        when(fittingDao.findActiveRequestItems(7L)).thenReturn(List.of(existing));

        var response = service.create(7L, new CreateVirtualFittingRequest(List.of(101L)));

        assertEquals(400L, response.fittingId());
        assertEquals("PROCESSING", response.status());
        verify(fittingDao, never()).insert(any());
    }

    @Test
    void rejectsNewRequestWhenBoundedBacklogIsFull() {
        when(productDao.findVirtualFittingCandidates(List.of(101L)))
                .thenReturn(List.of(candidate(101L, "T_SHIRT")));
        when(fittingDao.countActiveFittings()).thenReturn(10);

        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_QUEUE_FULL,
                () -> service.create(7L, new CreateVirtualFittingRequest(List.of(101L))));

        verify(fittingDao).lockAdmissionGate();
        verify(fittingDao).countActiveFittings();
        verify(fittingDao, never()).insert(any());
    }

    @Test
    void completedGetReturnsComparisonUrlsAndProductDetails() {
        VirtualFittingRecord fitting = record(501L, 7L, 11L, "COMPLETED");
        fitting.setResultImageKey("virtual-fittings/7/result.jpg");
        fitting.setModelVersion("VTO_V1");
        fitting.setIsSaved(false);
        when(fittingDao.findByMemberAndId(7L, 501L)).thenReturn(fitting);
        when(fittingDao.findProductsByFittingId(501L)).thenReturn(List.of(savedProduct(101L, "TOP", 0)));
        when(productImageService.resolveImageUrl("products/101.jpg"))
                .thenReturn("https://example.com/product.jpg");
        when(memberImageDao.findActiveImageById(7L, 11L)).thenReturn(personImage(11L));
        when(resultStorage.createPresignedUrl("virtual-fittings/7/result.jpg"))
                .thenReturn("https://example.com/result?signature=private");

        var response = service.get(7L, 501L);

        assertEquals("COMPLETED", response.status());
        assertEquals(11L, response.originalImageId());
        assertEquals("/api/members/me/images/active/content?imageId=11", response.originalImageUrl());
        assertEquals("https://example.com/result?signature=private", response.resultImageUrl());
        assertEquals("https://example.com/product.jpg", response.products().getFirst().imageUrl());
        assertEquals(GarmentCategory.TOP, response.products().getFirst().garmentCategory());
    }

    @Test
    void processingAndFailedGetDoNotCreateResultUrl() {
        for (String status : List.of("PENDING", "PROCESSING", "FAILED")) {
            VirtualFittingRecord fitting = record(501L, 7L, 11L, status);
            fitting.setErrorCode("VIRTUAL_FITTING_TIMEOUT");
            when(fittingDao.findByMemberAndId(7L, 501L)).thenReturn(fitting);
            when(fittingDao.findProductsByFittingId(501L)).thenReturn(List.of());
            when(memberImageDao.findActiveImageById(7L, 11L)).thenReturn(null);

            var response = service.get(7L, 501L);
            assertEquals(status, response.status());
            assertNull(response.resultImageUrl());
            if ("FAILED".equals(status)) {
                assertEquals("VIRTUAL_FITTING_TIMEOUT", response.errorCode());
            }
        }
        verifyNoInteractions(resultStorage);
    }

    @Test
    void getHidesOtherMembersAndDeletedRecordsAsNotFound() {
        when(fittingDao.findByMemberAndId(7L, 999L)).thenReturn(null);
        assertCode(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND,
                () -> service.get(7L, 999L));
        verifyNoInteractions(productImageService, resultStorage);
    }

    private List<VirtualFittingProduct> capturedProducts() {
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(fittingDao).insertProducts(captor.capture());
        @SuppressWarnings("unchecked")
        List<VirtualFittingProduct> products = captor.getValue();
        return products;
    }

    private void assertCode(ErrorCode expected, Runnable action) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expected, exception.getErrorCode());
    }

    private MemberImage personImage(Long id) {
        MemberImage image = new MemberImage();
        image.setImageId(id);
        image.setMemberId(7L);
        image.setImageKey("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa.jpg");
        image.setContentType("image/jpeg");
        image.setIsActive(true);
        return image;
    }

    private VirtualFittingProductCandidate candidate(Long id, String category) {
        VirtualFittingProductCandidate product = new VirtualFittingProductCandidate();
        product.setProductId(id);
        product.setProductName("상품 " + id);
        product.setPrice(59000);
        product.setStatus("ON_SALE");
        product.setStockQuantity(10L);
        product.setCategoryCode(category);
        product.setImageKey("products/" + id + ".jpg");
        return product;
    }

    private VirtualFittingRecord record(Long id, Long memberId, Long imageId, String status) {
        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setFittingId(id);
        fitting.setMemberId(memberId);
        fitting.setImageId(imageId);
        fitting.setRequestId("a4b07c28-0a3c-4e0a-9067-3f88e4d09501");
        fitting.setStatus(status);
        fitting.setIsSaved(false);
        fitting.setCreatedAt(LocalDateTime.of(2026, 12, 16, 0, 0));
        return fitting;
    }

    private VirtualFittingProduct savedProduct(Long id, String category, int order) {
        VirtualFittingProduct product = new VirtualFittingProduct();
        product.setProductId(id);
        product.setGarmentCategory(category);
        product.setDisplayOrder(order);
        product.setProductName("상품 " + id);
        product.setPrice(59000);
        product.setImageKey("products/" + id + ".jpg");
        return product;
    }
}
