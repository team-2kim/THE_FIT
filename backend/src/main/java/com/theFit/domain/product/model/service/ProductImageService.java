package com.theFit.domain.product.model.service;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductImageService {

    private final S3Presigner s3Presigner;

    @Value("${app.storage.s3.bucket}")
    private String bucket;

    @Value("${app.storage.s3.presigned-url-ttl}")
    private Duration ttl;

    public String resolveImageUrl(String imageKey) {

        if (imageKey == null || imageKey.isBlank()) {
            return null;
        }

        // 기존 HTTPS 이미지 URL 호환
        if (imageKey.startsWith("https://")) {
            return imageKey;
        }

        // 등록된 무신사 상품 이미지 경로만 허용
        if (!imageKey.startsWith("musinsa/")) {
            return null;
        }

        if (bucket == null || bucket.isBlank()) {

            log.warn("상품 이미지 S3 버킷이 설정되지 않았습니다.");

            return null;
        }

        try {

            GetObjectRequest objectRequest =
                    GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(imageKey)
                            .build();

            GetObjectPresignRequest presignRequest =
                    GetObjectPresignRequest.builder()
                            .signatureDuration(ttl)
                            .getObjectRequest(objectRequest)
                            .build();

            return s3Presigner
                    .presignGetObject(presignRequest)
                    .url()
                    .toString();

        } catch (SdkException e) {

            log.warn(
                    "상품 이미지 URL 생성 실패: {}",
                    e.getClass().getSimpleName()
            );

            return null;
        }
    }
}