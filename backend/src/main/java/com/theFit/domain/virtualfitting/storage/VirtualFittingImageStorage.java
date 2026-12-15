package com.theFit.domain.virtualfitting.storage;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class VirtualFittingImageStorage {

    private static final int MAX_IMAGE_SIZE = 10 * 1024 * 1024;

    private final S3Client s3Client;

    @Value("${app.storage.s3.bucket}")
    private String bucket;

    public void assertConfigured() {
        if (bucket == null || bucket.isBlank()) {
            throw new BusinessException(
                    VirtualFittingErrorCode.FITTING_STORAGE_NOT_CONFIGURED
            );
        }
    }

    public byte[] downloadProductImage(String imageKey) {

        assertConfigured();

        if (imageKey == null || imageKey.isBlank()) {
            throw new BusinessException(
                    VirtualFittingErrorCode.PRODUCT_IMAGE_NOT_FOUND
            );
        }

        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(imageKey)
                .build();

        try (ResponseInputStream<GetObjectResponse> response =
                     s3Client.getObject(request)) {

            Long contentLength = response.response().contentLength();

            if (contentLength != null && contentLength > MAX_IMAGE_SIZE) {
                response.abort();

                throw new BusinessException(
                        VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE
                );
            }

            byte[] imageBytes =
                    response.readNBytes(MAX_IMAGE_SIZE + 1);

            if (imageBytes.length > MAX_IMAGE_SIZE) {
                response.abort();

                throw new BusinessException(
                        VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE
                );
            }

            if (imageBytes.length == 0) {
                throw new BusinessException(
                        VirtualFittingErrorCode.INVALID_FITTING_IMAGE
                );
            }

            return imageBytes;

        } catch (S3Exception e) {

            log.warn(
                    "상품 이미지 S3 조회 실패. statusCode={}, requestId={}",
                    e.statusCode(),
                    e.requestId()
            );

            if (e.statusCode() == 404) {
                throw new BusinessException(
                        VirtualFittingErrorCode.PRODUCT_IMAGE_NOT_FOUND
                );
            }

            throw new BusinessException(
                    VirtualFittingErrorCode.PRODUCT_IMAGE_DOWNLOAD_FAILED
            );

        } catch (SdkException | IOException e) {

            log.warn(
                    "상품 이미지 다운로드 실패. cause={}",
                    e.getClass().getSimpleName()
            );

            throw new BusinessException(
                    VirtualFittingErrorCode.PRODUCT_IMAGE_DOWNLOAD_FAILED
            );
        }
    }
}
