package com.theFit.domain.virtualfitting.client;

import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiRequest;
import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiRequest.Garment;
import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiRequest.Image;
import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiResult;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.dto.GarmentCategory;
import com.theFit.domain.virtualfitting.model.service.GarmentCategoryMapper;
import com.theFit.global.exception.BusinessException;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeoutException;

@Slf4j
@Component
public class VirtualFittingAiClient {

    private static final String ENDPOINT = "/internal/v1/virtual-fittings";
    private static final int MAX_IMAGE_SIZE = 10 * 1024 * 1024;
    private static final Set<String> SUPPORTED_IMAGE_TYPES = Set.of(
            MediaType.IMAGE_JPEG_VALUE,
            MediaType.IMAGE_PNG_VALUE,
            "image/webp"
    );
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private final RestClient restClient;
    private final GarmentCategoryMapper categoryMapper;

    public VirtualFittingAiClient(
            @Qualifier("virtualFittingRestClient") RestClient restClient,
            GarmentCategoryMapper categoryMapper
    ) {
        this.restClient = restClient;
        this.categoryMapper = categoryMapper;
    }

    public VirtualFittingAiResult generate(VirtualFittingAiRequest request) {
        List<GarmentCategory> categories = validateRequest(request);
        MultiValueMap<String, ?> multipart = buildMultipart(request, categories);

        ResponseEntity<byte[]> response;
        try {
            response = restClient.post()
                    .uri(ENDPOINT)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .accept(MediaType.IMAGE_JPEG, MediaType.APPLICATION_JSON)
                    .body(multipart)
                    .retrieve()
                    .toEntity(byte[].class);
        } catch (ResourceAccessException e) {
            if (isTimeout(e)) {
                throw new BusinessException(
                        VirtualFittingErrorCode.VIRTUAL_FITTING_TIMEOUT
                );
            }
            throw new BusinessException(
                    VirtualFittingErrorCode.VIRTUAL_FITTING_UNAVAILABLE
            );
        } catch (RestClientResponseException e) {
            throw translateAiError(e);
        } catch (RestClientException e) {
            log.warn("가상 피팅 AI 요청 처리 실패. cause={}", e.getClass().getSimpleName());
            throw new BusinessException(
                    VirtualFittingErrorCode.VIRTUAL_FITTING_FAILED
            );
        }

        return validateResponse(request, response);
    }

    private List<GarmentCategory> validateRequest(VirtualFittingAiRequest request) {
        if (request == null || !isUuid(request.requestId())
                || request.garments() == null || request.garments().isEmpty()) {
            throw new BusinessException(
                    VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST
            );
        }

        validateImage(request.personImage());

        List<GarmentCategory> categories = new ArrayList<>(request.garments().size());
        for (Garment garment : request.garments()) {
            if (garment == null || garment.productId() == null || garment.productId() <= 0) {
                throw new BusinessException(
                        VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST
                );
            }

            categories.add(categoryMapper.map(garment.categoryCode()));
            validateImage(garment.image());
        }

        return categories;
    }

    private void validateImage(Image image) {
        if (image == null || image.bytes() == null || image.bytes().length == 0) {
            throw new BusinessException(
                    VirtualFittingErrorCode.INVALID_FITTING_IMAGE
            );
        }
        if (image.bytes().length > MAX_IMAGE_SIZE) {
            throw new BusinessException(
                    VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE
            );
        }

        String contentType = image.contentType();
        if (contentType == null
                || !SUPPORTED_IMAGE_TYPES.contains(contentType.trim().toLowerCase(Locale.ROOT))) {
            throw new BusinessException(
                    VirtualFittingErrorCode.UNSUPPORTED_MEDIA_TYPE
            );
        }
    }

    private MultiValueMap<String, ?> buildMultipart(
            VirtualFittingAiRequest request,
            List<GarmentCategory> categories
    ) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("requestId", request.requestId());

        Image personImage = request.personImage();
        String personFilename = "person" + extension(personImage.contentType());
        builder.part("personImage", resource(personImage, personFilename))
                .filename(personFilename)
                .contentType(MediaType.parseMediaType(personImage.contentType()));

        List<GarmentMetadata> metadata = new ArrayList<>(request.garments().size());
        for (int i = 0; i < request.garments().size(); i++) {
            Garment garment = request.garments().get(i);
            GarmentCategory category = categories.get(i);
            metadata.add(new GarmentMetadata(garment.productId(), category.name()));
        }

        String garmentsJson;
        try {
            garmentsJson = JSON_MAPPER.writeValueAsString(metadata);
        } catch (Exception e) {
            throw new BusinessException(
                    VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST
            );
        }
        builder.part("garments", garmentsJson).contentType(MediaType.APPLICATION_JSON);

        for (int i = 0; i < request.garments().size(); i++) {
            Image garmentImage = request.garments().get(i).image();
            String filename = "garment-" + (i + 1) + extension(garmentImage.contentType());
            builder.part("garmentImage", resource(garmentImage, filename))
                    .filename(filename)
                    .contentType(MediaType.parseMediaType(garmentImage.contentType()));
        }

        return builder.build();
    }

    private ByteArrayResource resource(Image image, String filename) {
        return new ByteArrayResource(image.bytes()) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
    }

    private String extension(String contentType) {
        return switch (contentType.trim().toLowerCase(Locale.ROOT)) {
            case MediaType.IMAGE_JPEG_VALUE -> ".jpg";
            case MediaType.IMAGE_PNG_VALUE -> ".png";
            case "image/webp" -> ".webp";
            default -> throw new BusinessException(
                    VirtualFittingErrorCode.UNSUPPORTED_MEDIA_TYPE
            );
        };
    }

    private VirtualFittingAiResult validateResponse(
            VirtualFittingAiRequest request,
            ResponseEntity<byte[]> response
    ) {
        byte[] imageBytes = response.getBody();
        String responseRequestId = response.getHeaders().getFirst("X-Request-Id");
        String modelVersion = response.getHeaders().getFirst("X-Model-Version");
        MediaType contentType = response.getHeaders().getContentType();

        if (imageBytes == null || imageBytes.length == 0
                || !request.requestId().equals(responseRequestId)
                || modelVersion == null || modelVersion.isBlank()
                || contentType == null || !MediaType.IMAGE_JPEG.isCompatibleWith(contentType)
                || !isValidJpeg(imageBytes)) {
            throw new BusinessException(VirtualFittingErrorCode.AI_INVALID_RESPONSE);
        }

        return new VirtualFittingAiResult(
                responseRequestId,
                modelVersion,
                imageBytes
        );
    }

    private boolean isValidJpeg(byte[] imageBytes) {
        try (ImageInputStream input = ImageIO.createImageInputStream(
                new ByteArrayInputStream(imageBytes)
        )) {
            if (input == null) {
                return false;
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return false;
            }

            ImageReader reader = readers.next();
            try {
                if (!"JPEG".equalsIgnoreCase(reader.getFormatName())) {
                    return false;
                }
                reader.setInput(input, true, true);
                return reader.read(0) != null;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private BusinessException translateAiError(RestClientResponseException exception) {
        int statusCode = exception.getStatusCode().value();
        String aiCode = extractAiErrorCode(exception.getResponseBodyAsByteArray());
        VirtualFittingErrorCode errorCode = switch (aiCode == null ? "" : aiCode) {
            case "INVALID_REQUEST" -> VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST;
            case "INVALID_IMAGE" -> VirtualFittingErrorCode.INVALID_FITTING_IMAGE;
            case "INVALID_SERVICE_TOKEN" -> VirtualFittingErrorCode.AI_SERVICE_AUTHENTICATION_FAILED;
            case "VIRTUAL_FITTING_FORBIDDEN" -> VirtualFittingErrorCode.AI_SERVICE_FORBIDDEN;
            case "IMAGE_TOO_LARGE" -> VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE;
            case "UNSUPPORTED_MEDIA_TYPE" -> VirtualFittingErrorCode.UNSUPPORTED_MEDIA_TYPE;
            case "UNSUPPORTED_GARMENT_CATEGORY" -> VirtualFittingErrorCode.UNSUPPORTED_GARMENT_CATEGORY;
            case "UNSUITABLE_IMAGE" -> VirtualFittingErrorCode.UNSUITABLE_FITTING_IMAGE;
            case "AI_RATE_LIMIT_EXCEEDED" -> VirtualFittingErrorCode.AI_RATE_LIMIT_EXCEEDED;
            case "VIRTUAL_FITTING_UNAVAILABLE" -> VirtualFittingErrorCode.VIRTUAL_FITTING_UNAVAILABLE;
            case "VIRTUAL_FITTING_TIMEOUT" -> VirtualFittingErrorCode.VIRTUAL_FITTING_TIMEOUT;
            case "VIRTUAL_FITTING_FAILED" -> VirtualFittingErrorCode.VIRTUAL_FITTING_FAILED;
            default -> errorForStatus(statusCode);
        };

        log.warn(
                "가상 피팅 AI 서버 오류 응답. status={}, errorCode={}",
                statusCode,
                aiCode
        );
        return new BusinessException(errorCode);
    }

    private VirtualFittingErrorCode errorForStatus(int statusCode) {
        return switch (statusCode) {
            case 400 -> VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST;
            case 401 -> VirtualFittingErrorCode.AI_SERVICE_AUTHENTICATION_FAILED;
            case 403 -> VirtualFittingErrorCode.AI_SERVICE_FORBIDDEN;
            case 413 -> VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE;
            case 415 -> VirtualFittingErrorCode.UNSUPPORTED_MEDIA_TYPE;
            case 422 -> VirtualFittingErrorCode.AI_INVALID_RESPONSE;
            case 429 -> VirtualFittingErrorCode.AI_RATE_LIMIT_EXCEEDED;
            case 503 -> VirtualFittingErrorCode.VIRTUAL_FITTING_UNAVAILABLE;
            case 504 -> VirtualFittingErrorCode.VIRTUAL_FITTING_TIMEOUT;
            default -> VirtualFittingErrorCode.VIRTUAL_FITTING_FAILED;
        };
    }

    private String extractAiErrorCode(byte[] responseBody) {
        if (responseBody == null || responseBody.length == 0) {
            return null;
        }
        try {
            AiErrorResponse response = JSON_MAPPER.readValue(
                    responseBody,
                    AiErrorResponse.class
            );
            return response.error() == null ? null : response.error().code();
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isTimeout(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException || cause instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }

    private boolean isUuid(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            return UUID.fromString(value).toString().equals(value.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private record GarmentMetadata(Long productId, String garmentCategory) {
    }

    private record AiErrorResponse(Boolean success, AiErrorDetail error) {
    }

    private record AiErrorDetail(String code, String message) {
    }
}
