package com.theFit.domain.virtualfitting.storage;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VirtualFittingResultStorageTest {
    private S3Client s3Client;
    private VirtualFittingResultStorage storage;

    @BeforeEach
    void setUp() {
        s3Client = mock(S3Client.class);
        storage = new VirtualFittingResultStorage(s3Client, mock(S3Presigner.class));
        ReflectionTestUtils.setField(storage, "bucket", "user-test-bucket");
    }

    @Test
    void uploadsPrivateJpegToMemberScopedKey() {
        when(s3Client.putObject(any(PutObjectRequest.class), any(software.amazon.awssdk.core.sync.RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().eTag("test").build());

        String key = storage.upload(42L, jpeg());

        assertTrue(key.matches("virtual-fittings/42/[0-9a-f-]{36}\\.jpg"));
        var request = org.mockito.ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(request.capture(), any(software.amazon.awssdk.core.sync.RequestBody.class));
        assertEquals("user-test-bucket", request.getValue().bucket());
        assertEquals(key, request.getValue().key());
        assertEquals("image/jpeg", request.getValue().contentType());
        assertNull(request.getValue().acl());
    }

    @Test
    void reportsS3UploadFailureWithoutExposingAwsDetails() {
        when(s3Client.putObject(any(PutObjectRequest.class), any(software.amazon.awssdk.core.sync.RequestBody.class)))
                .thenThrow(S3Exception.builder().statusCode(500).message("internal").build());

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.upload(42L, jpeg())
        );
        assertEquals(VirtualFittingErrorCode.FITTING_RESULT_UPLOAD_FAILED,
                exception.getErrorCode());
    }

    @Test
    void rejectsUploadWhenUserBucketIsMissing() {
        ReflectionTestUtils.setField(storage, "bucket", " ");
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.upload(42L, jpeg())
        );
        assertEquals(VirtualFittingErrorCode.FITTING_STORAGE_NOT_CONFIGURED,
                exception.getErrorCode());
        verifyNoInteractions(s3Client);
    }

    @Test
    void rejectsOversizedAiOutputBeforeUploading() {
        byte[] oversized = new byte[10 * 1024 * 1024 + 1];
        oversized[0] = (byte) 0xff;
        oversized[1] = (byte) 0xd8;
        oversized[2] = (byte) 0xff;
        oversized[oversized.length - 2] = (byte) 0xff;
        oversized[oversized.length - 1] = (byte) 0xd9;

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.upload(42L, oversized)
        );
        assertEquals(VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE,
                exception.getErrorCode());
        verifyNoInteractions(s3Client);
    }

    @Test
    void deletesOrphanUsingConfiguredUserBucket() {
        storage.delete("virtual-fittings/42/result.jpg");
        var request = org.mockito.ArgumentCaptor.forClass(
                software.amazon.awssdk.services.s3.model.DeleteObjectRequest.class
        );
        verify(s3Client).deleteObject(request.capture());
        assertEquals("user-test-bucket", request.getValue().bucket());
        assertEquals("virtual-fittings/42/result.jpg", request.getValue().key());
    }

    private byte[] jpeg() {
        return new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0x00,
                (byte) 0xff, (byte) 0xd9};
    }
}
