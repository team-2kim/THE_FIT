package com.theFit.domain.virtualfitting.client;

import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest.BodyProfile;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest.Product;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.Data;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.ProductAnalysis;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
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
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeoutException;

@Slf4j
@Component
public class StylingReportAiClient {

    private static final String ENDPOINT = "/internal/v1/styling-reports";
    private static final int MAX_IMAGE_SIZE = 10 * 1024 * 1024;
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private final RestClient restClient;

    public StylingReportAiClient(
            @Qualifier("stylingReportRestClient") RestClient restClient
    ) {
        this.restClient = restClient;
    }

    public Data generate(StylingReportAiRequest request) {
        validateRequest(request);
        MultiValueMap<String, ?> multipart = buildMultipart(request);

        ResponseEntity<StylingReportAiResponse> response;
        try {
            response = restClient.post()
                    .uri(ENDPOINT)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(multipart)
                    .retrieve()
                    .toEntity(StylingReportAiResponse.class);
        } catch (ResourceAccessException e) {
            if (isTimeout(e)) {
                throw new BusinessException(
                        VirtualFittingErrorCode.STYLING_REPORT_TIMEOUT
                );
            }
            throw new BusinessException(
                    VirtualFittingErrorCode.STYLING_REPORT_UNAVAILABLE
            );
        } catch (RestClientResponseException e) {
            throw translateAiError(e);
        } catch (RestClientException e) {
            log.warn("스타일링 리포트 AI 요청 처리 실패. cause={}", e.getClass().getSimpleName());
            throw new BusinessException(
                    VirtualFittingErrorCode.STYLING_REPORT_FAILED
            );
        }

        return validateResponse(request, response.getBody());
    }

    private void validateRequest(StylingReportAiRequest request) {
        if (request == null || !isCanonicalUuid(request.requestId())
                || request.fittingId() == null || request.fittingId() <= 0) {
            throw new BusinessException(
                    VirtualFittingErrorCode.INVALID_STYLING_REPORT_REQUEST
            );
        }

        validateBodyProfile(request.bodyProfile());
        validateProducts(request.products());

        byte[] fittingImage = request.fittingImage();
        if (fittingImage == null || fittingImage.length == 0) {
            throw new BusinessException(
                    VirtualFittingErrorCode.INVALID_FITTING_IMAGE
            );
        }
        if (fittingImage.length > MAX_IMAGE_SIZE) {
            throw new BusinessException(
                    VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE
            );
        }
        if (!isJpeg(fittingImage)) {
            throw new BusinessException(
                    VirtualFittingErrorCode.INVALID_FITTING_IMAGE
            );
        }
    }

    private void validateBodyProfile(BodyProfile bodyProfile) {
        if (bodyProfile == null
                || isBlank(bodyProfile.classificationVersion())
                || isBlank(bodyProfile.analysisText())
                || bodyProfile.bodyTags() == null
                || bodyProfile.bodyTags().stream().anyMatch(this::isBlank)) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
        }

        boolean determined = "DETERMINED".equals(bodyProfile.classificationStatus());
        boolean undetermined = "UNDETERMINED".equals(bodyProfile.classificationStatus());
        if (determined) {
            if (bodyProfile.bodyType() == null
                    || !Set.of("STRAIGHT", "WAVE", "NATURAL").contains(bodyProfile.bodyType())) {
                throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
            }
        } else if (undetermined) {
            if (bodyProfile.bodyType() != null || !bodyProfile.bodyTags().isEmpty()) {
                throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
            }
        } else {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_BODY_PROFILE);
        }
    }

    private void validateProducts(List<Product> products) {
        if (products == null || products.isEmpty()) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_PRODUCT_DATA);
        }

        Set<Long> productIds = new HashSet<>();
        for (Product product : products) {
            if (product == null || product.productId() == null || product.productId() <= 0
                    || isBlank(product.productName())
                    || isBlank(product.categoryCode())
                    || isBlank(product.styleCode())
                    || !productIds.add(product.productId())) {
                throw new BusinessException(VirtualFittingErrorCode.INVALID_PRODUCT_DATA);
            }
        }
    }

    private MultiValueMap<String, ?> buildMultipart(StylingReportAiRequest request) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();

        String metadata;
        try {
            metadata = JSON_MAPPER.writeValueAsString(new Metadata(
                    request.requestId(),
                    request.fittingId(),
                    request.bodyProfile(),
                    request.products()
            ));
        } catch (Exception e) {
            throw new BusinessException(
                    VirtualFittingErrorCode.INVALID_STYLING_REPORT_REQUEST
            );
        }

        builder.part("metadata", metadata)
                .contentType(MediaType.APPLICATION_JSON);
        builder.part("fittingImage", new ByteArrayResource(request.fittingImage()) {
                    @Override
                    public String getFilename() {
                        return "fitting-result.jpg";
                    }
                })
                .filename("fitting-result.jpg")
                .contentType(MediaType.IMAGE_JPEG);

        return builder.build();
    }

    private Data validateResponse(
            StylingReportAiRequest request,
            StylingReportAiResponse response
    ) {
        if (response == null || !Boolean.TRUE.equals(response.success())
                || response.data() == null) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_GENERATED_REPORT);
        }

        Data data = response.data();
        String expectedAnalysisType = "DETERMINED".equals(
                request.bodyProfile().classificationStatus()
        ) ? "PERSONALIZED" : "GENERAL";

        if (!request.requestId().equals(data.requestId())
                || !request.fittingId().equals(data.fittingId())
                || !"STYLING_REPORT_V1".equals(data.reportVersion())
                || !expectedAnalysisType.equals(data.analysisType())
                || isBlank(data.summary())
                || isBlank(data.modelVersion())
                || !hasExactlyOneAnalysisPerProduct(request.products(), data.productAnalyses())
                || !isValidTextList(data.stylingTips())
                || !isValidTextList(data.alternativeSuggestions())) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_GENERATED_REPORT);
        }

        return data;
    }

    private boolean hasExactlyOneAnalysisPerProduct(
            List<Product> products,
            List<ProductAnalysis> analyses
    ) {
        if (analyses == null || analyses.size() != products.size()) {
            return false;
        }

        Set<Long> requestedIds = products.stream()
                .map(Product::productId)
                .collect(java.util.stream.Collectors.toSet());
        Set<Long> analyzedIds = new HashSet<>();
        for (ProductAnalysis analysis : analyses) {
            if (analysis == null || analysis.productId() == null
                    || isBlank(analysis.suitabilityReason())
                    || !isValidTextList(analysis.designElements())
                    || !isValidTextList(analysis.considerations())
                    || !analyzedIds.add(analysis.productId())) {
                return false;
            }
        }
        return requestedIds.equals(analyzedIds);
    }

    private boolean isValidTextList(List<String> values) {
        return values != null && values.stream().noneMatch(this::isBlank);
    }

    private boolean isJpeg(byte[] imageBytes) {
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
        int status = exception.getStatusCode().value();
        String aiCode = extractAiErrorCode(exception.getResponseBodyAsByteArray());
        VirtualFittingErrorCode errorCode = switch (aiCode == null ? "" : aiCode) {
            case "INVALID_REQUEST" -> VirtualFittingErrorCode.INVALID_STYLING_REPORT_REQUEST;
            case "INVALID_IMAGE" -> VirtualFittingErrorCode.INVALID_FITTING_IMAGE;
            case "INVALID_SERVICE_TOKEN" -> VirtualFittingErrorCode.AI_SERVICE_AUTHENTICATION_FAILED;
            case "STYLING_REPORT_FORBIDDEN" -> VirtualFittingErrorCode.AI_SERVICE_FORBIDDEN;
            case "IMAGE_TOO_LARGE" -> VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE;
            case "UNSUPPORTED_MEDIA_TYPE" -> VirtualFittingErrorCode.UNSUPPORTED_MEDIA_TYPE;
            case "INVALID_BODY_PROFILE" -> VirtualFittingErrorCode.INVALID_BODY_PROFILE;
            case "INVALID_PRODUCT_DATA" -> VirtualFittingErrorCode.INVALID_PRODUCT_DATA;
            case "AI_RATE_LIMIT_EXCEEDED" -> VirtualFittingErrorCode.AI_RATE_LIMIT_EXCEEDED;
            case "STYLING_REPORT_FAILED" -> VirtualFittingErrorCode.STYLING_REPORT_FAILED;
            case "INVALID_GENERATED_REPORT" -> VirtualFittingErrorCode.INVALID_GENERATED_REPORT;
            case "STYLING_REPORT_UNAVAILABLE" -> VirtualFittingErrorCode.STYLING_REPORT_UNAVAILABLE;
            case "STYLING_REPORT_TIMEOUT" -> VirtualFittingErrorCode.STYLING_REPORT_TIMEOUT;
            default -> errorForStatus(status);
        };

        log.warn(
                "스타일링 리포트 AI 서버 오류 응답. status={}, errorCode={}",
                status,
                aiCode
        );
        return new BusinessException(errorCode);
    }

    private VirtualFittingErrorCode errorForStatus(int status) {
        return switch (status) {
            case 400 -> VirtualFittingErrorCode.INVALID_STYLING_REPORT_REQUEST;
            case 401 -> VirtualFittingErrorCode.AI_SERVICE_AUTHENTICATION_FAILED;
            case 403 -> VirtualFittingErrorCode.AI_SERVICE_FORBIDDEN;
            case 413 -> VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE;
            case 415 -> VirtualFittingErrorCode.UNSUPPORTED_MEDIA_TYPE;
            case 422 -> VirtualFittingErrorCode.INVALID_GENERATED_REPORT;
            case 429 -> VirtualFittingErrorCode.AI_RATE_LIMIT_EXCEEDED;
            case 503 -> VirtualFittingErrorCode.STYLING_REPORT_UNAVAILABLE;
            case 504 -> VirtualFittingErrorCode.STYLING_REPORT_TIMEOUT;
            default -> VirtualFittingErrorCode.STYLING_REPORT_FAILED;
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

    private boolean isCanonicalUuid(String value) {
        if (isBlank(value)) {
            return false;
        }
        try {
            return UUID.fromString(value).toString().equals(value);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record Metadata(
            String requestId,
            Long fittingId,
            BodyProfile bodyProfile,
            List<Product> products
    ) {
    }

    private record AiErrorResponse(Boolean success, AiErrorDetail error) {
    }

    private record AiErrorDetail(String code, String message) {
    }
}
