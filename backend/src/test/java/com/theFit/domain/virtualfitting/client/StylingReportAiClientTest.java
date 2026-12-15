package com.theFit.domain.virtualfitting.client;

import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest.BodyProfile;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiRequest.Product;
import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse.Data;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class StylingReportAiClientTest {

    private static final String REQUEST_ID =
            "b2c3d4e5-2222-4222-8222-23456789abcd";
    private static final long FITTING_ID = 1001L;
    private static final String URL =
            "http://localhost:8000/internal/v1/styling-reports";

    private MockRestServiceServer server;
    private StylingReportAiClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8000")
                .defaultHeader("Authorization", "Bearer report-test-token");

        server = MockRestServiceServer.bindTo(builder).build();
        client = new StylingReportAiClient(builder.build());
    }

    @Test
    @DisplayName("스타일링 리포트 multipart 요청과 응답을 검증")
    void generateSuccess() throws IOException {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer report-test-token"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andExpect(content().string(containsString("name=\"metadata\"")))
                .andExpect(content().string(containsString("Content-Type: application/json")))
                .andExpect(content().string(containsString(REQUEST_ID)))
                .andExpect(content().string(containsString("\"fittingId\":1001")))
                .andExpect(content().string(containsString("\"classificationStatus\":\"DETERMINED\"")))
                .andExpect(content().string(containsString("\"categoryCode\":\"SHIRT_BLOUSE\"")))
                .andExpect(content().string(containsString("filename=\"fitting-result.jpg\"")))
                .andExpect(content().string(containsString("image/jpeg")))
                .andExpect(content().string(containsString("name=\"fittingImage\"")))
                .andRespond(withSuccess(validResponse(), MediaType.APPLICATION_JSON));

        Data result = client.generate(request());

        assertEquals(REQUEST_ID, result.requestId());
        assertEquals(FITTING_ID, result.fittingId());
        assertEquals("PERSONALIZED", result.analysisType());
        assertEquals(2, result.productAnalyses().size());
        assertEquals("STYLING_REPORT_V1", result.reportVersion());
        server.verify();
    }

    @Test
    @DisplayName("요청되지 않은 상품 분석이 있으면 응답을 거부")
    void rejectAnalysisForUnknownProduct() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(
                        validResponse().replace("\"productId\": 205", "\"productId\": 999"),
                        MediaType.APPLICATION_JSON
                ));

        assertError(
                VirtualFittingErrorCode.INVALID_GENERATED_REPORT,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("요청 ID가 다른 리포트 응답은 거부")
    void rejectMismatchedRequestId() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(
                        validResponse().replace(REQUEST_ID, "c3d4e5f6-3333-4333-8333-3456789abcde"),
                        MediaType.APPLICATION_JSON
                ));

        assertError(
                VirtualFittingErrorCode.INVALID_GENERATED_REPORT,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("AI의 체형 프로필 오류를 매핑")
    void mapBodyProfileError() {
        expectAiError(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_BODY_PROFILE");

        assertError(
                VirtualFittingErrorCode.INVALID_BODY_PROFILE,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("AI의 리포트 응답 검증 오류를 매핑")
    void mapInvalidGeneratedReportError() {
        expectAiError(HttpStatus.INTERNAL_SERVER_ERROR, "INVALID_GENERATED_REPORT");

        assertError(
                VirtualFittingErrorCode.INVALID_GENERATED_REPORT,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("AI 호출 한도 오류를 매핑")
    void mapRateLimitError() {
        expectAiError(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMIT_EXCEEDED");

        assertError(
                VirtualFittingErrorCode.AI_RATE_LIMIT_EXCEEDED,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("AI 시간 초과 오류를 매핑")
    void mapTimeoutError() {
        expectAiError(HttpStatus.GATEWAY_TIMEOUT, "STYLING_REPORT_TIMEOUT");

        assertError(
                VirtualFittingErrorCode.STYLING_REPORT_TIMEOUT,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("미확정 체형은 bodyType null과 빈 bodyTags로 전달")
    void sendGeneralForUndeterminedProfile() throws IOException {
        StylingReportAiRequest undetermined = requestWith(
                new BodyProfile(
                        "BODY_RULE_V2",
                        "UNDETERMINED",
                        null,
                        List.of(),
                        "대표 체형 판정을 보류했습니다."
                ),
                products(),
                jpeg()
        );
        server.expect(requestTo(URL))
                .andExpect(content().string(containsString("\"bodyType\":null")))
                .andExpect(content().string(containsString("\"bodyTags\":[]")))
                .andRespond(withSuccess(
                        validResponse().replace("PERSONALIZED", "GENERAL"),
                        MediaType.APPLICATION_JSON
                ));

        assertEquals("GENERAL", client.generate(undetermined).analysisType());
        server.verify();
    }

    @Test
    @DisplayName("미확정 체형인데 체형 태그가 있으면 AI 호출 전 거부")
    void rejectUndeterminedProfileTags() throws IOException {
        StylingReportAiRequest invalid = requestWith(
                new BodyProfile(
                        "BODY_RULE_V2",
                        "UNDETERMINED",
                        null,
                        List.of("SLOPED_SHOULDERS"),
                        "대표 체형 판정을 보류했습니다."
                ),
                products(),
                jpeg()
        );

        assertError(
                VirtualFittingErrorCode.INVALID_BODY_PROFILE,
                () -> client.generate(invalid)
        );
    }

    @Test
    @DisplayName("중복 상품 ID는 AI 호출 전 거부")
    void rejectDuplicateProductIds() throws IOException {
        List<Product> duplicateProducts = List.of(
                products().get(0),
                products().get(0)
        );
        StylingReportAiRequest invalid = requestWith(
                request().bodyProfile(), duplicateProducts, jpeg()
        );

        assertError(
                VirtualFittingErrorCode.INVALID_PRODUCT_DATA,
                () -> client.generate(invalid)
        );
    }

    @Test
    @DisplayName("JPEG가 아닌 피팅 이미지는 AI 호출 전 거부")
    void rejectNonJpegBeforeRequest() {
        StylingReportAiRequest invalid = requestWith(
                request().bodyProfile(), products(), new byte[]{1, 2, 3}
        );

        assertError(
                VirtualFittingErrorCode.INVALID_FITTING_IMAGE,
                () -> client.generate(invalid)
        );
    }

    private StylingReportAiRequest request() {
        try {
            return requestWith(
                    new BodyProfile(
                            "BODY_RULE_V1",
                            "DETERMINED",
                            "WAVE",
                            List.of("THIN_CHEST", "SLOPED_SHOULDERS"),
                            "설문 응답을 기반으로 웨이브 유형으로 판정되었습니다."
                    ),
                    products(),
                    jpeg()
            );
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private StylingReportAiRequest requestWith(
            BodyProfile bodyProfile,
            List<Product> products,
            byte[] fittingImage
    ) {
        return new StylingReportAiRequest(
                REQUEST_ID,
                FITTING_ID,
                bodyProfile,
                products,
                fittingImage
        );
    }

    private List<Product> products() {
        return List.of(
                new Product(
                        101L,
                        "옥스포드 셔츠",
                        "SHIRT_BLOUSE",
                        "BASIC_MINIMAL",
                        "베이직한 셔츠",
                        "REGULAR",
                        "NORMAL",
                        "COLLAR",
                        "면"
                ),
                new Product(
                        205L,
                        "와이드 슬랙스",
                        "SLACKS",
                        "CLASSIC_FORMAL",
                        null,
                        "WIDE",
                        "LONG",
                        null,
                        "폴리에스터"
                )
        );
    }

    private void expectAiError(HttpStatus status, String errorCode) {
        server.expect(requestTo(URL))
                .andRespond(withStatus(status)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"success":false,"error":{"code":"%s","message":"AI error"}}
                                """.formatted(errorCode)));
    }

    private String validResponse() {
        return """
                {
                  "success": true,
                  "data": {
                    "requestId": "%s",
                    "fittingId": %d,
                    "reportVersion": "STYLING_REPORT_V1",
                    "analysisType": "PERSONALIZED",
                    "summary": "베이직한 미니멀 코디입니다.",
                    "productAnalyses": [
                      {
                        "productId": 101,
                        "suitabilityReason": "레귤러 핏 셔츠가 자연스러운 실루엣을 만듭니다.",
                        "designElements": ["핏: REGULAR", "기장: NORMAL"],
                        "considerations": ["실제 착용 시 어깨 여유분을 확인하세요."]
                      },
                      {
                        "productId": 205,
                        "suitabilityReason": "와이드 슬랙스가 여유로운 실루엣을 만듭니다.",
                        "designElements": ["핏: WIDE", "기장: LONG"],
                        "considerations": ["신발 높이에 맞는 기장을 확인하세요."]
                      }
                    ],
                    "stylingTips": ["셔츠를 바지 안에 넣어 보세요."],
                    "alternativeSuggestions": ["가벼운 소재의 블라우스도 활용할 수 있습니다."],
                    "modelVersion": "GEMINI_V1"
                  }
                }
                """.formatted(REQUEST_ID, FITTING_ID);
    }

    private byte[] jpeg() throws IOException {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", output);
        return output.toByteArray();
    }

    private void assertError(VirtualFittingErrorCode expected, Runnable action) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expected, exception.getErrorCode());
    }
}
