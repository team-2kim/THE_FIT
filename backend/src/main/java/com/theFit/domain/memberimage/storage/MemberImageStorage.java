package com.theFit.domain.memberimage.storage;

import com.theFit.domain.memberimage.exception.MemberImageErrorCode;
import com.theFit.global.exception.BusinessException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

import java.nio.file.Files;
import java.nio.file.Path;

import java.util.Set;
import java.util.UUID;

@Component
public class MemberImageStorage {

    private static final long MAX_FILE_SIZE =
            10L * 1024 * 1024;

    private static final Set<String> ALLOWED_TYPES =
            Set.of(
                    "image/jpeg",
                    "image/png",
                    "image/webp"
            );

    private final Path root;

    public MemberImageStorage(
            @Value("${app.storage.member-images}")
            String storagePath
    ) {

        this.root = Path.of(storagePath)
                .toAbsolutePath()
                .normalize();
    }

    // 파일 유효성 검증
    public String validate(MultipartFile file) {

        if (file == null || file.isEmpty()) {

            throw new BusinessException(
                    MemberImageErrorCode.EMPTY_FILE
            );
        }

        if (file.getSize() > MAX_FILE_SIZE) {

            throw new BusinessException(
                    MemberImageErrorCode.FILE_TOO_LARGE
            );
        }

        String contentType =
                file.getContentType();

        if (contentType == null
                || !ALLOWED_TYPES.contains(contentType)) {

            throw new BusinessException(
                    MemberImageErrorCode.INVALID_IMAGE_TYPE
            );
        }

        try (InputStream input = file.getInputStream()) {

            byte[] header =
                    input.readNBytes(12);

            if (!matchesSignature(header, contentType)) {

                throw new BusinessException(
                        MemberImageErrorCode.INVALID_IMAGE
                );
            }

        } catch (IOException e) {

            throw new BusinessException(
                    MemberImageErrorCode.IMAGE_STORAGE_ERROR
            );
        }

        return contentType;
    }

    // 파일 저장
    public String store(
            MultipartFile file,
            String contentType
    ) {

        String extension = switch (contentType) {

            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";

            default -> throw new BusinessException(
                    MemberImageErrorCode.INVALID_IMAGE_TYPE
            );
        };

        String imageKey =
                UUID.randomUUID() + extension;

        Path target =
                resolve(imageKey);

        try {

            Files.createDirectories(root);

            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target);
            }

            return imageKey;

        } catch (IOException e) {

            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // 파일 정리 실패
            }

            throw new BusinessException(
                    MemberImageErrorCode.IMAGE_STORAGE_ERROR
            );
        }
    }

    // 파일 조회
    public byte[] read(String imageKey) {

        try {

            Path target = resolve(imageKey);
            if (Files.size(target) > MAX_FILE_SIZE) {
                throw new BusinessException(MemberImageErrorCode.FILE_TOO_LARGE);
            }

            return Files.readAllBytes(
                    target
            );

        } catch (BusinessException e) {

            throw e;

        } catch (IOException e) {

            throw new BusinessException(
                    MemberImageErrorCode.IMAGE_STORAGE_ERROR
            );
        }
    }

    // 파일 삭제
    public void delete(String imageKey) {

        try {

            Files.deleteIfExists(
                    resolve(imageKey)
            );

        } catch (IOException e) {

            throw new BusinessException(
                    MemberImageErrorCode.IMAGE_STORAGE_ERROR
            );
        }
    }

    // 경로 조작 방지
    private Path resolve(String imageKey) {

        if (imageKey == null
                || !imageKey.matches(
                "[0-9a-f-]{36}\\.(jpg|png|webp)"
        )) {

            throw new BusinessException(
                    MemberImageErrorCode.IMAGE_STORAGE_ERROR
            );
        }

        Path target =
                root.resolve(imageKey).normalize();

        if (!target.startsWith(root)) {

            throw new BusinessException(
                    MemberImageErrorCode.IMAGE_STORAGE_ERROR
            );
        }

        return target;
    }

    // 원본 파일명 정제
    public String safeFilename(String filename) {

        if (filename == null || filename.isBlank()) {
            return "image";
        }

        String normalized =
                filename.replace('\\', '/');

        String name =
                normalized.substring(
                        normalized.lastIndexOf('/') + 1
                );

        name = name.replaceAll("\\p{Cntrl}", "");

        if (name.isBlank()) {
            return "image";
        }

        return name.length() > 255
                ? name.substring(0, 255)
                : name;
    }

    // MIME 타입과 파일 시그니처 비교
    private boolean matchesSignature(
            byte[] header,
            String contentType
    ) {

        return switch (contentType) {

            case "image/jpeg" ->
                    header.length >= 3
                            && (header[0] & 0xFF) == 0xFF
                            && (header[1] & 0xFF) == 0xD8
                            && (header[2] & 0xFF) == 0xFF;

            case "image/png" ->
                    header.length >= 8
                            && (header[0] & 0xFF) == 0x89
                            && header[1] == 0x50
                            && header[2] == 0x4E
                            && header[3] == 0x47
                            && header[4] == 0x0D
                            && header[5] == 0x0A
                            && header[6] == 0x1A
                            && header[7] == 0x0A;

            case "image/webp" ->
                    header.length >= 12
                            && header[0] == 'R'
                            && header[1] == 'I'
                            && header[2] == 'F'
                            && header[3] == 'F'
                            && header[8] == 'W'
                            && header[9] == 'E'
                            && header[10] == 'B'
                            && header[11] == 'P';

            default -> false;
        };
    }
}
