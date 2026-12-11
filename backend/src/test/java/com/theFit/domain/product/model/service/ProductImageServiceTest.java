package com.theFit.domain.product.model.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductImageServiceTest {

    private S3Presigner s3Presigner;
    private ProductImageService service;

    @BeforeEach
    void setUp() {

        s3Presigner = mock(S3Presigner.class);

        service = new ProductImageService(s3Presigner);

        ReflectionTestUtils.setField(
                service, "bucket", "test-bucket"
        );

        ReflectionTestUtils.setField(
                service, "ttl", Duration.ofMinutes(30)
        );
    }

    @Test
    @DisplayName("기존 HTTPS 이미지 URL은 그대로 반환")
    void resolveHttpsImageUrl() {

        String url = "https://example.com/image.jpg";

        assertEquals(url, service.resolveImageUrl(url));

        verifyNoInteractions(s3Presigner);
    }

    @Test
    @DisplayName("이미지 경로가 null이면 null 반환")
    void resolveNullImageUrl() {

        assertNull(service.resolveImageUrl(null));

        verifyNoInteractions(s3Presigner);
    }

    @Test
    @DisplayName("S3 버킷 설정이 없으면 null 반환")
    void resolveWithoutBucket() {

        ReflectionTestUtils.setField(
                service, "bucket", ""
        );

        assertNull(
                service.resolveImageUrl("musinsa/123/main.jpg")
        );

        verifyNoInteractions(s3Presigner);
    }

    @Test
    @DisplayName("AWS 인증 실패 시 null 반환")
    void resolveWithSdkClientException() {

        when(s3Presigner.presignGetObject(
                any(GetObjectPresignRequest.class)
        )).thenThrow(
                SdkClientException.create("Credentials not found")
        );

        assertNull(
                service.resolveImageUrl("musinsa/123/main.jpg")
        );
    }

    @Test
    @DisplayName("S3 서명 생성 중 IllegalStateException 발생 시 null 반환")
    void resolveWithIllegalStateException() {

        when(s3Presigner.presignGetObject(
                any(GetObjectPresignRequest.class)
        )).thenThrow(
                new IllegalStateException("Presign failed")
        );

        assertNull(
                service.resolveImageUrl("musinsa/123/main.jpg")
        );
    }
}