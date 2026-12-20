package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.bodyprofile.model.dao.BodyProfileDao;
import com.theFit.domain.bodyprofile.model.dto.BodyProfileResponse;
import com.theFit.domain.memberimage.model.dao.MemberImageDao;
import com.theFit.domain.memberimage.model.dto.MemberImage;
import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dto.VirtualFittingProductCandidate;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingRequest;
import com.theFit.domain.virtualfitting.model.dto.CreateVirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRequestItem;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.VirtualFittingQueueCapacity;
import com.theFit.domain.virtualfitting.storage.VirtualFittingImageStorage;
import com.theFit.domain.virtualfitting.storage.VirtualFittingResultStorage;
import com.theFit.domain.virtualfitting.storage.SampleModelStorage;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VirtualFittingServiceImpl implements VirtualFittingService {
    private static final String ORIGINAL_IMAGE_URL =
            "/api/members/me/images/active/content?imageId=";

    private final MemberImageDao memberImageDao;
    private final ProductDao productDao;
    private final VirtualFittingDao virtualFittingDao;
    private final GarmentCategoryMapper categoryMapper;
    private final GarmentCombinationValidator combinationValidator;
    private final ProductImageService productImageService;
    private final VirtualFittingImageStorage productImageStorage;
    private final VirtualFittingResultStorage resultStorage;
    private final BodyProfileDao bodyProfileDao;
    private final JsonMapper jsonMapper;

    @Override
    @Transactional
    public CreateVirtualFittingResponse create(
            Long memberId,
            CreateVirtualFittingRequest request
    ) {
        if (memberId == null || request == null || request.productIds() == null
                || request.productIds().isEmpty()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        if (request.productIds().size() > 4) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_GARMENT_COMBINATION);
        }
        if (new HashSet<>(request.productIds()).size() != request.productIds().size()) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_GARMENT_COMBINATION);
        }
        if (request.productIds().stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST);
        }
        productImageStorage.assertConfigured();
        resultStorage.assertConfigured();

        Long lockedMemberId = memberImageDao.lockActiveMember(memberId);
        if (lockedMemberId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        MemberImage personImage = memberImageDao.findActiveImage(memberId);
        Long imageId = personImage == null ? null : personImage.getImageId();
        String sampleBodyType = null;
        if (personImage == null) {
            var profile = bodyProfileDao.findByMemberId(memberId);
            if (profile != null && "COMPLETED".equals(profile.getAnalysisStatus())) {
                sampleBodyType = BodyProfileResponse.from(profile, jsonMapper).fittingBodyType();
            }
            if (!SampleModelStorage.supports(sampleBodyType)) {
                throw new BusinessException(VirtualFittingErrorCode.MEMBER_IMAGE_NOT_FOUND);
            }
        }

        List<VirtualFittingProductCandidate> candidates =
                productDao.findVirtualFittingCandidates(request.productIds());
        Map<Long, VirtualFittingProductCandidate> byId = new LinkedHashMap<>();
        for (VirtualFittingProductCandidate candidate : candidates) {
            byId.put(candidate.getProductId(), candidate);
        }
        if (byId.size() != request.productIds().size()) {
            throw new BusinessException(VirtualFittingErrorCode.PRODUCT_NOT_FOUND);
        }

        List<GarmentCategory> categories = new ArrayList<>(request.productIds().size());
        List<VirtualFittingProduct> fittingProducts = new ArrayList<>(request.productIds().size());
        for (int order = 0; order < request.productIds().size(); order++) {
            Long productId = request.productIds().get(order);
            VirtualFittingProductCandidate candidate = byId.get(productId);
            if (candidate == null) {
                throw new BusinessException(VirtualFittingErrorCode.PRODUCT_NOT_FOUND);
            }
            if (!"ON_SALE".equals(candidate.getStatus())) {
                throw new BusinessException(VirtualFittingErrorCode.PRODUCT_NOT_ON_SALE);
            }
            if (candidate.getStockQuantity() == null || candidate.getStockQuantity() <= 0) {
                throw new BusinessException(VirtualFittingErrorCode.PRODUCT_OUT_OF_STOCK);
            }
            if (candidate.getImageKey() == null || candidate.getImageKey().isBlank()) {
                throw new BusinessException(VirtualFittingErrorCode.PRODUCT_IMAGE_NOT_FOUND);
            }

            GarmentCategory category = categoryMapper.map(candidate.getCategoryCode());
            categories.add(category);
            VirtualFittingProduct fittingProduct = new VirtualFittingProduct();
            fittingProduct.setProductId(productId);
            fittingProduct.setGarmentCategory(category.name());
            fittingProduct.setDisplayOrder(order);
            fittingProducts.add(fittingProduct);
        }
        combinationValidator.validate(request.productIds(), categories);

        CreateVirtualFittingResponse duplicate = findDuplicate(
                memberId,
                imageId,
                sampleBodyType,
                request.productIds()
        );
        if (duplicate != null) {
            return duplicate;
        }

        // Serialize only the admission check and inserts so concurrent members cannot exceed the cap.
        if (virtualFittingDao.lockAdmissionGate() == null) {
            throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }
        if (virtualFittingDao.countActiveFittings()
                >= VirtualFittingQueueCapacity.MAX_ACTIVE_JOBS) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_QUEUE_FULL);
        }

        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setMemberId(memberId);
        fitting.setImageId(imageId);
        fitting.setSampleBodyType(sampleBodyType);
        fitting.setRequestId(UUID.randomUUID().toString());
        fitting.setStatus("PENDING");
        if (virtualFittingDao.insert(fitting) != 1) {
            throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }

        for (VirtualFittingProduct product : fittingProducts) {
            product.setFittingId(fitting.getFittingId());
        }
        if (virtualFittingDao.insertProducts(fittingProducts) != fittingProducts.size()) {
            throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }

        VirtualFittingRecord saved = virtualFittingDao.findById(fitting.getFittingId());
        return new CreateVirtualFittingResponse(
                fitting.getFittingId(),
                "PENDING",
                saved == null ? null : saved.getCreatedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public VirtualFittingResponse get(Long memberId, Long fittingId) {
        VirtualFittingRecord fitting =
                virtualFittingDao.findByMemberAndId(memberId, fittingId);
        if (fitting == null) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND);
        }

        List<VirtualFittingResponse.Product> products = virtualFittingDao
                .findProductsByFittingId(fittingId)
                .stream()
                .map(product -> new VirtualFittingResponse.Product(
                        product.getProductId(),
                        product.getProductName(),
                        product.getPrice(),
                        productImageService.resolveImageUrl(product.getImageKey()),
                        GarmentCategory.valueOf(product.getGarmentCategory()),
                        product.getDisplayOrder()
                ))
                .toList();

        String originalImageUrl = fitting.getImageId() == null
                ? SampleModelStorage.publicUrl(fitting.getSampleBodyType())
                : (memberImageDao.findActiveImageById(memberId, fitting.getImageId()) == null
                        ? null : ORIGINAL_IMAGE_URL + fitting.getImageId());
        String resultImageUrl = "COMPLETED".equals(fitting.getStatus())
                && fitting.getResultImageKey() != null
                ? resultStorage.createPresignedUrl(fitting.getResultImageKey())
                : null;

        return new VirtualFittingResponse(
                fitting.getFittingId(),
                fitting.getStatus(),
                products,
                fitting.getImageId(),
                originalImageUrl,
                resultImageUrl,
                fitting.getModelVersion(),
                Boolean.TRUE.equals(fitting.getIsSaved()),
                fitting.getSavedAt(),
                fitting.getErrorCode(),
                fitting.getCreatedAt(),
                fitting.getCompletedAt()
        );
    }

    private CreateVirtualFittingResponse findDuplicate(
            Long memberId,
            Long imageId,
            String sampleBodyType,
            List<Long> productIds
    ) {
        Set<Long> requestedIds = new HashSet<>(productIds);
        List<VirtualFittingRequestItem> items =
                virtualFittingDao.findActiveRequestItems(memberId);
        Map<Long, List<VirtualFittingRequestItem>> byFitting = new LinkedHashMap<>();
        for (VirtualFittingRequestItem item : items) {
            byFitting.computeIfAbsent(item.getFittingId(), ignored -> new ArrayList<>()).add(item);
        }
        for (List<VirtualFittingRequestItem> fittingItems : byFitting.values()) {
            VirtualFittingRequestItem first = fittingItems.getFirst();
            Set<Long> existingIds = fittingItems.stream()
                    .map(VirtualFittingRequestItem::getProductId)
                    .collect(java.util.stream.Collectors.toSet());
            if (Objects.equals(first.getImageId(), imageId)
                    && Objects.equals(first.getSampleBodyType(), sampleBodyType)
                    && existingIds.equals(requestedIds)) {
                return new CreateVirtualFittingResponse(
                        first.getFittingId(), first.getStatus(), first.getCreatedAt()
                );
            }
        }
        return null;
    }
}
