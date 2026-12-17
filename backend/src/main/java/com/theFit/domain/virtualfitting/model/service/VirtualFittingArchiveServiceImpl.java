package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.SavedVirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingArchivePageResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingResponse;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingSaveResponse;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.domain.virtualfitting.storage.VirtualFittingResultStorage;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VirtualFittingArchiveServiceImpl implements VirtualFittingArchiveService {
    private static final int MAX_PAGE_SIZE = 100;

    private final VirtualFittingDao virtualFittingDao;
    private final ProductImageService productImageService;
    private final VirtualFittingResultStorage resultStorage;

    @Override
    @Transactional
    public VirtualFittingSaveResponse save(Long memberId, Long fittingId) {
        VirtualFittingRecord fitting = requireOwnedForUpdate(memberId, fittingId);
        if (!"COMPLETED".equals(fitting.getStatus())) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_SAVE_NOT_COMPLETED);
        }
        if (!Boolean.TRUE.equals(fitting.getIsSaved())) {
            virtualFittingDao.markSaved(memberId, fittingId);
            fitting = requireOwnedForUpdate(memberId, fittingId);
        }
        return saveResponse(fitting);
    }

    @Override
    @Transactional
    public VirtualFittingSaveResponse unsave(Long memberId, Long fittingId) {
        VirtualFittingRecord fitting = requireOwnedForUpdate(memberId, fittingId);
        if (Boolean.TRUE.equals(fitting.getIsSaved()) || fitting.getSavedAt() != null) {
            virtualFittingDao.markUnsaved(memberId, fittingId);
            fitting = requireOwnedForUpdate(memberId, fittingId);
        }
        return saveResponse(fitting);
    }

    @Override
    @Transactional(readOnly = true)
    public VirtualFittingArchivePageResponse getSaved(Long memberId, int page, int size) {
        requireMember(memberId);
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }

        long offset = (long) (page - 1) * size;
        List<VirtualFittingRecord> fittings = virtualFittingDao.findSavedFittings(
                memberId, offset, size
        );
        long totalElements = virtualFittingDao.countSavedFittings(memberId);
        Map<Long, List<VirtualFittingProduct>> productsByFittingId = loadProducts(fittings);
        List<SavedVirtualFittingResponse> items = fittings.stream()
                .map(fitting -> toSavedResponse(
                        fitting,
                        productsByFittingId.getOrDefault(fitting.getFittingId(), List.of())
                ))
                .toList();
        int totalPages = (int) ((totalElements + size - 1) / size);

        return new VirtualFittingArchivePageResponse(
                items, page, size, totalElements, totalPages
        );
    }

    @Override
    @Transactional
    public void delete(Long memberId, Long fittingId) {
        VirtualFittingRecord fitting = requireOwnedForUpdate(memberId, fittingId);
        if ("PENDING".equals(fitting.getStatus()) || "PROCESSING".equals(fitting.getStatus())) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_DELETE_IN_PROGRESS);
        }
        if (virtualFittingDao.findActiveStylingReportStatusForUpdate(fittingId) != null) {
            throw new BusinessException(VirtualFittingErrorCode.STYLING_REPORT_IN_PROGRESS);
        }
        if (virtualFittingDao.softDelete(memberId, fittingId) != 1) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND);
        }
    }

    private Map<Long, List<VirtualFittingProduct>> loadProducts(
            List<VirtualFittingRecord> fittings
    ) {
        if (fittings.isEmpty()) return Map.of();
        List<Long> fittingIds = fittings.stream().map(VirtualFittingRecord::getFittingId).toList();
        Map<Long, List<VirtualFittingProduct>> productsByFittingId = new LinkedHashMap<>();
        for (VirtualFittingProduct product : virtualFittingDao.findProductsByFittingIds(fittingIds)) {
            productsByFittingId.computeIfAbsent(product.getFittingId(), ignored -> new ArrayList<>())
                    .add(product);
        }
        return productsByFittingId;
    }

    private SavedVirtualFittingResponse toSavedResponse(
            VirtualFittingRecord fitting,
            List<VirtualFittingProduct> products
    ) {
        List<VirtualFittingResponse.Product> productResponses = products.stream()
                .map(product -> new VirtualFittingResponse.Product(
                        product.getProductId(),
                        product.getProductName(),
                        product.getPrice(),
                        productImageService.resolveImageUrl(product.getImageKey()),
                        GarmentCategory.valueOf(product.getGarmentCategory()),
                        product.getDisplayOrder()
                ))
                .toList();
        String resultImageUrl = fitting.getResultImageKey() == null
                ? null
                : resultStorage.createPresignedUrl(fitting.getResultImageKey());

        return new SavedVirtualFittingResponse(
                fitting.getFittingId(),
                fitting.getStatus(),
                productResponses,
                resultImageUrl,
                fitting.getModelVersion(),
                Boolean.TRUE.equals(fitting.getIsSaved()),
                fitting.getSavedAt(),
                fitting.getCreatedAt(),
                fitting.getCompletedAt()
        );
    }

    private VirtualFittingRecord requireOwnedForUpdate(Long memberId, Long fittingId) {
        requireMember(memberId);
        VirtualFittingRecord fitting = virtualFittingDao.findByMemberAndIdForUpdate(
                memberId, fittingId
        );
        if (fitting == null) {
            throw new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_NOT_FOUND);
        }
        return fitting;
    }

    private void requireMember(Long memberId) {
        if (memberId == null) throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }

    private VirtualFittingSaveResponse saveResponse(VirtualFittingRecord fitting) {
        return new VirtualFittingSaveResponse(
                fitting.getFittingId(),
                Boolean.TRUE.equals(fitting.getIsSaved()),
                fitting.getSavedAt()
        );
    }
}
