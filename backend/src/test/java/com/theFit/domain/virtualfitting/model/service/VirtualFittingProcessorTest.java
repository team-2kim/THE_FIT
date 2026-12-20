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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VirtualFittingProcessorTest {
    private VirtualFittingDao fittingDao;
    private MemberImageDao memberImageDao;
    private MemberImageStorage memberImageStorage;
    private VirtualFittingImageStorage productImageStorage;
    private VirtualFittingResultStorage resultStorage;
    private VirtualFittingAiClient aiClient;
    private VirtualFittingStateService stateService;
    private VirtualFittingProcessor processor;
    private SampleModelStorage sampleModelStorage;

    @BeforeEach
    void setUp() {
        fittingDao = mock(VirtualFittingDao.class);
        memberImageDao = mock(MemberImageDao.class);
        memberImageStorage = mock(MemberImageStorage.class);
        productImageStorage = mock(VirtualFittingImageStorage.class);
        resultStorage = mock(VirtualFittingResultStorage.class);
        aiClient = mock(VirtualFittingAiClient.class);
        stateService = mock(VirtualFittingStateService.class);
        sampleModelStorage = mock(SampleModelStorage.class);
        processor = new VirtualFittingProcessor(
                fittingDao, memberImageDao, memberImageStorage, productImageStorage,
                resultStorage, new FittingImageValidator(), aiClient, stateService, sampleModelStorage
        );
        VirtualFittingRecord fitting = fitting();
        when(fittingDao.findById(501L)).thenReturn(fitting);
        when(memberImageDao.findActiveImageById(7L, 11L)).thenReturn(personImage());
        when(memberImageStorage.read("person.jpg")).thenReturn(jpeg());
        when(fittingDao.findProductsByFittingId(501L)).thenReturn(List.of(product()));
        when(productImageStorage.downloadProductImage("products/101.jpg"))
                .thenReturn(png());
        when(aiClient.generate(any(VirtualFittingAiRequest.class)))
                .thenReturn(new VirtualFittingAiResult(fitting.getRequestId(), "VTO_V1", jpeg()));
        when(resultStorage.upload(eq(7L), any(byte[].class)))
                .thenReturn("virtual-fittings/7/result.jpg");
        when(stateService.complete(501L, "virtual-fittings/7/result.jpg", "VTO_V1"))
                .thenReturn(true);
    }

    @Test
    void generatesAiRequestAndCompletesAfterUpload() {
        processor.process(501L);

        var request = org.mockito.ArgumentCaptor.forClass(VirtualFittingAiRequest.class);
        verify(aiClient).generate(request.capture());
        org.junit.jupiter.api.Assertions.assertEquals("TOP", request.getValue().garments().getFirst().categoryCode());
        org.junit.jupiter.api.Assertions.assertEquals(101L, request.getValue().garments().getFirst().productId());
        verify(resultStorage).upload(7L, jpeg());
        verify(stateService).complete(501L, "virtual-fittings/7/result.jpg", "VTO_V1");
        verify(stateService, never()).fail(anyLong(), anyString());
    }

    @Test
    void passesRecordedSampleModelToAiWithoutReadingMemberPhoto() {
        VirtualFittingRecord fitting = fitting();
        fitting.setImageId(null);
        fitting.setSampleBodyType("STRAIGHT");
        when(fittingDao.findById(501L)).thenReturn(fitting);
        when(sampleModelStorage.read("STRAIGHT")).thenReturn(png());

        processor.process(501L);

        var request = org.mockito.ArgumentCaptor.forClass(VirtualFittingAiRequest.class);
        verify(aiClient).generate(request.capture());
        org.junit.jupiter.api.Assertions.assertArrayEquals(png(), request.getValue().personImage().bytes());
        org.junit.jupiter.api.Assertions.assertEquals("image/png", request.getValue().personImage().contentType());
        verifyNoInteractions(memberImageDao, memberImageStorage);
        verify(stateService).complete(501L, "virtual-fittings/7/result.jpg", "VTO_V1");
    }

    @Test
    void doesNotSubstituteAnotherPhotoAfterOriginalIsChanged() {
        when(memberImageDao.findActiveImageById(7L, 11L)).thenReturn(null);

        processor.process(501L);

        verify(memberImageStorage, never()).read(anyString());
        verifyNoInteractions(aiClient, resultStorage);
        verify(stateService).fail(501L, VirtualFittingErrorCode.MEMBER_IMAGE_NOT_FOUND.getCode());
    }

    @Test
    void storesAiTimeoutAsFailedStatusWithoutRetry() {
        when(aiClient.generate(any(VirtualFittingAiRequest.class)))
                .thenThrow(new BusinessException(VirtualFittingErrorCode.VIRTUAL_FITTING_TIMEOUT));

        processor.process(501L);

        verify(aiClient, times(1)).generate(any(VirtualFittingAiRequest.class));
        verify(resultStorage, never()).upload(anyLong(), any());
        verify(stateService).fail(501L, VirtualFittingErrorCode.VIRTUAL_FITTING_TIMEOUT.getCode());
    }

    @Test
    void recordsS3UploadFailure() {
        when(resultStorage.upload(eq(7L), any(byte[].class)))
                .thenThrow(new BusinessException(VirtualFittingErrorCode.FITTING_RESULT_UPLOAD_FAILED));

        processor.process(501L);

        verify(stateService).fail(501L, VirtualFittingErrorCode.FITTING_RESULT_UPLOAD_FAILED.getCode());
        verify(resultStorage, never()).delete(anyString());
    }

    @Test
    void removesUploadedObjectWhenDatabaseCompletionFails() {
        when(stateService.complete(501L, "virtual-fittings/7/result.jpg", "VTO_V1"))
                .thenThrow(new IllegalStateException("database unavailable"));

        processor.process(501L);

        verify(resultStorage).delete("virtual-fittings/7/result.jpg");
        verify(stateService).fail(501L, VirtualFittingErrorCode.VIRTUAL_FITTING_FAILED.getCode());
    }

    @Test
    void rejectsInvalidImageBeforeCallingAi() {
        when(productImageStorage.downloadProductImage("products/101.jpg"))
                .thenReturn(new byte[]{1, 2, 3});

        processor.process(501L);

        verifyNoInteractions(aiClient);
        verify(stateService).fail(501L, VirtualFittingErrorCode.INVALID_FITTING_IMAGE.getCode());
    }

    private VirtualFittingRecord fitting() {
        VirtualFittingRecord fitting = new VirtualFittingRecord();
        fitting.setFittingId(501L);
        fitting.setMemberId(7L);
        fitting.setImageId(11L);
        fitting.setRequestId("a4b07c28-0a3c-4e0a-9067-3f88e4d09501");
        fitting.setStatus("PROCESSING");
        return fitting;
    }

    private MemberImage personImage() {
        MemberImage image = new MemberImage();
        image.setImageId(11L);
        image.setMemberId(7L);
        image.setImageKey("person.jpg");
        image.setContentType("image/jpeg");
        return image;
    }

    private VirtualFittingProduct product() {
        VirtualFittingProduct product = new VirtualFittingProduct();
        product.setProductId(101L);
        product.setGarmentCategory("TOP");
        product.setDisplayOrder(0);
        product.setImageKey("products/101.jpg");
        return product;
    }

    private byte[] jpeg() {
        return new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0x00};
    }

    private byte[] png() {
        return new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
    }
}
