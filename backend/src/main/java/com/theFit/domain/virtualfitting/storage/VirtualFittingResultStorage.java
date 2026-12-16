package com.theFit.domain.virtualfitting.storage;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.core.ResponseInputStream;

import java.time.Duration;
import java.io.IOException;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class VirtualFittingResultStorage {
    private static final int MAX_IMAGE_SIZE = 10 * 1024 * 1024;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    @Value("${app.storage.s3.user-bucket:}")
    private String bucket;

    @Value("${app.storage.s3.presigned-url-ttl:30m}")
    private Duration presignedUrlTtl;

    public String upload(Long memberId, byte[] jpegBytes) {
        assertConfigured();
        if (jpegBytes == null || jpegBytes.length < 4) {
            throw new BusinessException(VirtualFittingErrorCode.AI_INVALID_RESPONSE);
        }
        if (jpegBytes.length > MAX_IMAGE_SIZE) {
            throw new BusinessException(VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE);
        }
        if ((jpegBytes[0] & 0xff) != 0xff
                || (jpegBytes[1] & 0xff) != 0xd8
                || (jpegBytes[2] & 0xff) != 0xff
                || (jpegBytes[jpegBytes.length - 2] & 0xff) != 0xff
                || (jpegBytes[jpegBytes.length - 1] & 0xff) != 0xd9) {
            throw new BusinessException(VirtualFittingErrorCode.AI_INVALID_RESPONSE);
        }
        String key = "virtual-fittings/" + memberId + "/" + UUID.randomUUID() + ".jpg";
        try {
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType("image/jpeg")
                            .build(),
                    RequestBody.fromBytes(jpegBytes)
            );
            return key;
        } catch (SdkException e) {
            log.warn("가상 피팅 결과 S3 업로드 실패. cause={}", e.getClass().getSimpleName());
            throw new BusinessException(VirtualFittingErrorCode.FITTING_RESULT_UPLOAD_FAILED);
        }
    }

    public String createPresignedUrl(String key) {
        assertConfigured();
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build();
        GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                .signatureDuration(presignedUrlTtl)
                .getObjectRequest(getObjectRequest)
                .build();
        try {
            return s3Presigner.presignGetObject(request).url().toString();
        } catch (SdkException | IllegalStateException e) {
            log.warn("가상 피팅 결과 URL 생성 실패. cause={}", e.getClass().getSimpleName());
            throw new BusinessException(VirtualFittingErrorCode.FITTING_RESULT_URL_FAILED);
        }
    }

    public byte[] download(String key) {
        assertConfigured();
        if (key == null || key.isBlank()) {
            throw new BusinessException(VirtualFittingErrorCode.FITTING_RESULT_DOWNLOAD_FAILED);
        }
        try (ResponseInputStream<GetObjectResponse> stream = s3Client.getObject(
                GetObjectRequest.builder().bucket(bucket).key(key).build()
        )) {
            byte[] bytes = stream.readNBytes(MAX_IMAGE_SIZE + 1);
            if (bytes.length == 0) {
                throw new BusinessException(VirtualFittingErrorCode.FITTING_RESULT_DOWNLOAD_FAILED);
            }
            if (bytes.length > MAX_IMAGE_SIZE) {
                throw new BusinessException(VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE);
            }
            return bytes;
        } catch (BusinessException exception) {
            throw exception;
        } catch (SdkException | IOException exception) {
            log.warn("가상 피팅 결과 S3 다운로드 실패. cause={}", exception.getClass().getSimpleName());
            throw new BusinessException(VirtualFittingErrorCode.FITTING_RESULT_DOWNLOAD_FAILED);
        }
    }

    public void delete(String key) {
        if (key == null || key.isBlank() || bucket == null || bucket.isBlank()) {
            return;
        }
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build());
        } catch (SdkException e) {
            log.error("가상 피팅 고아 객체 정리 실패. objectKey={}, cause={}",
                    key, e.getClass().getSimpleName());
            throw e;
        }
    }

    public void assertConfigured() {
        requireBucket();
    }

    private void requireBucket() {
        if (bucket == null || bucket.isBlank()) {
            throw new BusinessException(VirtualFittingErrorCode.FITTING_STORAGE_NOT_CONFIGURED);
        }
    }
}
