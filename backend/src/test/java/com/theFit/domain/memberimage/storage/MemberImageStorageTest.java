package com.theFit.domain.memberimage.storage;

import com.theFit.domain.memberimage.exception.MemberImageErrorCode;
import com.theFit.global.exception.BusinessException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MemberImageStorageTest {

    @TempDir
    Path tempDir;

    private MemberImageStorage storage;

    @BeforeEach
    void setUp() {
        storage = new MemberImageStorage(
                tempDir.toString()
        );
    }

    @Test
    @DisplayName("정상 PNG 파일 검증 및 저장")
    void storeValidImage() throws Exception {

        MockMultipartFile file =
                createPng();

        String contentType =
                storage.validate(file);

        String imageKey =
                storage.store(file, contentType);

        assertEquals("image/png", contentType);
        assertTrue(imageKey.endsWith(".png"));
        assertTrue(Files.exists(tempDir.resolve(imageKey)));

        assertArrayEquals(
                file.getBytes(),
                storage.read(imageKey)
        );
    }

    @Test
    @DisplayName("빈 파일 업로드 거절")
    void rejectEmptyFile() {

        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "empty.png",
                        "image/png",
                        new byte[0]
                );

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.validate(file)
        );

        assertEquals(
                MemberImageErrorCode.EMPTY_FILE,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("허용되지 않은 파일 형식 거절")
    void rejectInvalidContentType() {

        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "test.txt",
                        "text/plain",
                        "hello".getBytes()
                );

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.validate(file)
        );

        assertEquals(
                MemberImageErrorCode.INVALID_IMAGE_TYPE,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("위조된 이미지 파일 거절")
    void rejectFakeImage() {

        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "fake.png",
                        "image/png",
                        "not an image".getBytes()
                );

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.validate(file)
        );

        assertEquals(
                MemberImageErrorCode.INVALID_IMAGE,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("10MB 초과 파일 거절")
    void rejectOversizedImage() {

        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "large.png",
                        "image/png",
                        new byte[10 * 1024 * 1024 + 1]
                );

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.validate(file)
        );

        assertEquals(
                MemberImageErrorCode.FILE_TOO_LARGE,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("파일 삭제 성공")
    void deleteImage() throws Exception {

        MockMultipartFile file =
                createPng();

        String imageKey =
                storage.store(file, storage.validate(file));

        storage.delete(imageKey);

        assertFalse(
                Files.exists(tempDir.resolve(imageKey))
        );
    }

    @Test
    @DisplayName("상위 디렉터리 접근 거절")
    void rejectPathTraversal() {

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.read("../secret.png")
        );

        assertEquals(
                MemberImageErrorCode.IMAGE_STORAGE_ERROR,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("원본 파일명 경로 제거")
    void sanitizeFilename() {

        assertEquals(
                "photo.png",
                storage.safeFilename("../../photo.png")
        );

        assertEquals(
                "photo.png",
                storage.safeFilename("C:\\images\\photo.png")
        );
    }

    private MockMultipartFile createPng() throws Exception {

        BufferedImage image =
                new BufferedImage(
                        10,
                        10,
                        BufferedImage.TYPE_INT_RGB
                );

        ByteArrayOutputStream output =
                new ByteArrayOutputStream();

        ImageIO.write(image, "png", output);

        return new MockMultipartFile(
                "file",
                "photo.png",
                "image/png",
                output.toByteArray()
        );
    }
}