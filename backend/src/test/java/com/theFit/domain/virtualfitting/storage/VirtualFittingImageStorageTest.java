package com.theFit.domain.virtualfitting.storage;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VirtualFittingImageStorageTest {

    private static final int MAX_IMAGE_SIZE = 10 * 1024 * 1024;

    private S3Client s3Client;
    private VirtualFittingImageStorage imageStorage;

    @BeforeEach
    void setUp() {
        s3Client = mock(S3Client.class);
        imageStorage = new VirtualFittingImageStorage(s3Client);
        ReflectionTestUtils.setField(imageStorage, "bucket", "test-product-bucket");
    }

    @Test
    @DisplayName("S3에서 상품 이미지를 버킷과 키로 조회해 바이트를 반환")
    void downloadProductImageSuccess() {
        String imageKey = "products/123/main.jpg";
        byte[] expected = {1, 2, 3, 4};
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenReturn(response(expected, (long) expected.length));

        byte[] actual = imageStorage.downloadProductImage(imageKey);

        assertArrayEquals(expected, actual);
        org.mockito.ArgumentCaptor<GetObjectRequest> requestCaptor =
                org.mockito.ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(s3Client).getObject(requestCaptor.capture());
        assertEquals("test-product-bucket", requestCaptor.getValue().bucket());
        assertEquals(imageKey, requestCaptor.getValue().key());
    }

    @Test
    @DisplayName("버킷 설정이 null이면 저장소 미설정 오류")
    void downloadWithoutNullBucket() {
        ReflectionTestUtils.setField(imageStorage, "bucket", null);

        assertError(
                VirtualFittingErrorCode.FITTING_STORAGE_NOT_CONFIGURED,
                () -> imageStorage.downloadProductImage("products/123/main.jpg")
        );

        verifyNoInteractions(s3Client);
    }

    @Test
    @DisplayName("버킷 설정이 공백이면 저장소 미설정 오류")
    void downloadWithoutBlankBucket() {
        ReflectionTestUtils.setField(imageStorage, "bucket", " ");

        assertError(
                VirtualFittingErrorCode.FITTING_STORAGE_NOT_CONFIGURED,
                () -> imageStorage.downloadProductImage("products/123/main.jpg")
        );

        verifyNoInteractions(s3Client);
    }

    @Test
    @DisplayName("상품 이미지 키가 null이면 이미지 없음 오류")
    void downloadWithNullImageKey() {
        assertError(
                VirtualFittingErrorCode.PRODUCT_IMAGE_NOT_FOUND,
                () -> imageStorage.downloadProductImage(null)
        );

        verifyNoInteractions(s3Client);
    }

    @Test
    @DisplayName("상품 이미지 키가 공백이면 이미지 없음 오류")
    void downloadWithBlankImageKey() {
        assertError(
                VirtualFittingErrorCode.PRODUCT_IMAGE_NOT_FOUND,
                () -> imageStorage.downloadProductImage("  ")
        );

        verifyNoInteractions(s3Client);
    }

    @Test
    @DisplayName("빈 S3 객체는 유효하지 않은 이미지 오류")
    void downloadEmptyObject() {
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenReturn(response(new byte[0], 0L));

        assertError(
                VirtualFittingErrorCode.INVALID_FITTING_IMAGE,
                () -> imageStorage.downloadProductImage("products/123/empty.jpg")
        );
    }

    @Test
    @DisplayName("S3 객체 길이가 10 MiB를 초과하면 크기 초과 오류")
    void downloadObjectWithOversizedContentLength() {
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenReturn(response(new byte[0], (long) MAX_IMAGE_SIZE + 1));

        assertError(
                VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE,
                () -> imageStorage.downloadProductImage("products/123/large.jpg")
        );
    }

    @Test
    @DisplayName("길이 헤더가 없어도 실제 스트림이 10 MiB를 초과하면 거부")
    void downloadStreamLargerThanLimitWithoutContentLength() {
        byte[] oversized = new byte[MAX_IMAGE_SIZE + 1];
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenReturn(response(oversized, null));

        assertError(
                VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE,
                () -> imageStorage.downloadProductImage("products/123/large.jpg")
        );
    }

    @Test
    @DisplayName("정확히 10 MiB인 상품 이미지는 허용")
    void downloadImageAtSizeLimit() {
        byte[] expected = new byte[MAX_IMAGE_SIZE];
        expected[0] = 1;
        expected[MAX_IMAGE_SIZE - 1] = 2;
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenReturn(response(expected, (long) MAX_IMAGE_SIZE));

        byte[] actual = imageStorage.downloadProductImage("products/123/limit.jpg");

        assertArrayEquals(expected, actual);
    }

    @Test
    @DisplayName("S3에서 객체를 찾지 못하면 상품 이미지 없음 오류")
    void downloadWhenS3ReturnsNotFound() {
        S3Exception exception = s3Exception(404);
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(exception);

        assertError(
                VirtualFittingErrorCode.PRODUCT_IMAGE_NOT_FOUND,
                () -> imageStorage.downloadProductImage("products/123/missing.jpg")
        );
    }

    @Test
    @DisplayName("S3 접근이 거부되면 다운로드 실패 오류")
    void downloadWhenS3AccessIsDenied() {
        S3Exception exception = s3Exception(403);
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(exception);

        assertError(
                VirtualFittingErrorCode.PRODUCT_IMAGE_DOWNLOAD_FAILED,
                () -> imageStorage.downloadProductImage("products/123/private.jpg")
        );
    }

    @Test
    @DisplayName("AWS SDK 통신 예외는 다운로드 실패 오류")
    void downloadWhenSdkClientFails() {
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(SdkClientException.create("S3 request failed"));

        assertError(
                VirtualFittingErrorCode.PRODUCT_IMAGE_DOWNLOAD_FAILED,
                () -> imageStorage.downloadProductImage("products/123/main.jpg")
        );
    }

    @Test
    @DisplayName("S3 스트림 읽기 중 IOException은 다운로드 실패 오류")
    void downloadWhenStreamReadFails() {
        InputStream failingStream = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("stream read failed");
            }
        };
        ResponseInputStream<GetObjectResponse> response = new ResponseInputStream<>(
                GetObjectResponse.builder().build(),
                AbortableInputStream.create(failingStream)
        );
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(response);

        assertError(
                VirtualFittingErrorCode.PRODUCT_IMAGE_DOWNLOAD_FAILED,
                () -> imageStorage.downloadProductImage("products/123/broken.jpg")
        );
    }

    private ResponseInputStream<GetObjectResponse> response(
            byte[] imageBytes,
            Long contentLength
    ) {
        GetObjectResponse.Builder responseBuilder = GetObjectResponse.builder();
        if (contentLength != null) {
            responseBuilder.contentLength(contentLength);
        }

        return new ResponseInputStream<>(
                responseBuilder.build(),
                AbortableInputStream.create(new ByteArrayInputStream(imageBytes))
        );
    }

    private S3Exception s3Exception(int statusCode) {
        S3Exception exception = mock(S3Exception.class);
        when(exception.statusCode()).thenReturn(statusCode);
        when(exception.requestId()).thenReturn("test-request-id");
        return exception;
    }

    private void assertError(VirtualFittingErrorCode expected, Runnable action) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expected, exception.getErrorCode());
    }
}
