package com.theFit.domain.virtualfitting.model.service;

import com.theFit.domain.memberimage.model.dao.MemberImageDao;
import com.theFit.domain.memberimage.model.dto.MemberImage;
import com.theFit.domain.memberimage.storage.MemberImageStorage;
import com.theFit.domain.virtualfitting.client.VirtualFittingAiClient;
import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiRequest;
import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiResult;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dao.VirtualFittingDao;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.domain.virtualfitting.storage.FittingImageValidator;
import com.theFit.domain.virtualfitting.storage.SampleModelStorage;
import com.theFit.domain.virtualfitting.storage.VirtualFittingImageStorage;
import com.theFit.domain.virtualfitting.storage.VirtualFittingResultStorage;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class VirtualFittingProcessor {
    private final VirtualFittingDao virtualFittingDao;
    private final MemberImageDao memberImageDao;
    private final MemberImageStorage memberImageStorage;
    private final VirtualFittingImageStorage productImageStorage;
    private final VirtualFittingResultStorage resultStorage;
    private final FittingImageValidator imageValidator;
    private final VirtualFittingAiClient aiClient;
    private final VirtualFittingStateService stateService;
    private final SampleModelStorage sampleModelStorage;

    public void process(Long fittingId) {
        String uploadedResultKey = null;
        try {
            VirtualFittingRecord fitting = virtualFittingDao.findById(fittingId);
            if (fitting == null || !"PROCESSING".equals(fitting.getStatus())) {
                return;
            }

            byte[] personBytes;
            String personContentType;
            if (fitting.getImageId() == null) {
                personBytes = sampleModelStorage.read(fitting.getSampleBodyType());
                personContentType = imageValidator.validate(personBytes, "image/png");
            } else {
                MemberImage personImage = memberImageDao.findActiveImageById(
                        fitting.getMemberId(), fitting.getImageId()
                );
                if (personImage == null) {
                    throw new BusinessException(VirtualFittingErrorCode.MEMBER_IMAGE_NOT_FOUND);
                }
                personBytes = memberImageStorage.read(personImage.getImageKey());
                personContentType = imageValidator.validate(personBytes, personImage.getContentType());
            }

            List<VirtualFittingProduct> selectedProducts =
                    virtualFittingDao.findProductsByFittingId(fittingId);
            if (selectedProducts.isEmpty()) {
                throw new BusinessException(
                        VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST
                );
            }

            List<VirtualFittingAiRequest.Garment> garments =
                    new ArrayList<>(selectedProducts.size());
            for (VirtualFittingProduct product : selectedProducts) {
                byte[] garmentBytes = productImageStorage.downloadProductImage(product.getImageKey());
                String contentType = imageValidator.validate(garmentBytes, null);
                garments.add(new VirtualFittingAiRequest.Garment(
                        product.getProductId(),
                        product.getGarmentCategory(),
                        new VirtualFittingAiRequest.Image(garmentBytes, contentType)
                ));
            }

            VirtualFittingAiResult aiResult = aiClient.generate(
                    new VirtualFittingAiRequest(
                            fitting.getRequestId(),
                            new VirtualFittingAiRequest.Image(
                                    personBytes,
                                    personContentType
                            ),
                            garments
                    )
            );

            uploadedResultKey = resultStorage.upload(
                    fitting.getMemberId(),
                    aiResult.imageBytes()
            );
            boolean completed = stateService.complete(
                    fittingId,
                    uploadedResultKey,
                    aiResult.modelVersion()
            );
            if (!completed) {
                cleanupOrphan(uploadedResultKey, fittingId);
            }
        } catch (RuntimeException exception) {
            if (uploadedResultKey != null) {
                cleanupOrphan(uploadedResultKey, fittingId);
            }
            String errorCode = exception instanceof BusinessException businessException
                    ? businessException.getErrorCode().getCode()
                    : VirtualFittingErrorCode.VIRTUAL_FITTING_FAILED.getCode();
            try {
                stateService.fail(fittingId, errorCode);
            } catch (RuntimeException stateException) {
                log.error("가상 피팅 실패 상태 저장 실패. fittingId={}, cause={}",
                        fittingId, stateException.getClass().getSimpleName());
            }
            log.warn("가상 피팅 비동기 작업 실패. fittingId={}, errorCode={}", fittingId, errorCode);
        }
    }

    private void cleanupOrphan(String key, Long fittingId) {
        try {
            resultStorage.delete(key);
        } catch (RuntimeException exception) {
            log.error("가상 피팅 고아 객체 정리 실패. fittingId={}, cause={}",
                    fittingId, exception.getClass().getSimpleName());
        }
    }
}
