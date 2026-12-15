package com.theFit.domain.virtualfitting.client;

import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiRequest;
import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiRequest.Garment;
import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiRequest.Image;
import com.theFit.domain.virtualfitting.client.dto.VirtualFittingAiResult;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.domain.virtualfitting.model.service.GarmentCategoryMapper;
import com.theFit.global.exception.BusinessException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class VirtualFittingAiClientTest {

    private static final String REQUEST_ID =
            "a1b2c3d4-1111-4111-8111-123456789abc";
    private static final String URL =
            "http://localhost:8000/internal/v1/virtual-fittings";

    private MockRestServiceServer server;
    private VirtualFittingAiClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8000")
                .defaultHeader("Authorization", "Bearer fitting-test-token");

        server = MockRestServiceServer.bindTo(builder).build();
        client = new VirtualFittingAiClient(
                builder.build(),
                new GarmentCategoryMapper()
        );
    }

    @Test
    @DisplayName("가상 피팅 multipart 요청과 JPEG 응답을 처리")
    void generateSuccess() throws IOException {
        byte[] generatedImage = jpeg();

        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer fitting-test-token"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andExpect(content().string(containsString("name=\"requestId\"")))
                .andExpect(content().string(containsString(REQUEST_ID)))
                .andExpect(content().string(containsString(
                        "[{\"productId\":101,\"garmentCategory\":\"TOP\"},"
                                + "{\"productId\":205,\"garmentCategory\":\"BOTTOM\"}]"
                )))
                .andExpect(content().string(containsString("filename=\"person.jpg\"")))
                .andExpect(content().string(containsString("filename=\"garment-1.png\"")))
                .andExpect(content().string(containsString("filename=\"garment-2.webp\"")))
                .andRespond(withSuccess(generatedImage, MediaType.IMAGE_JPEG)
                        .header("X-Request-Id", REQUEST_ID)
                        .header("X-Model-Version", "VTO_V1"));

        VirtualFittingAiResult result = client.generate(request());

        assertEquals(REQUEST_ID, result.requestId());
        assertEquals("VTO_V1", result.modelVersion());
        assertArrayEquals(generatedImage, result.imageBytes());
        server.verify();
    }

    @Test
    @DisplayName("AI 응답의 요청 ID가 다르면 잘못된 응답 오류")
    void rejectMismatchedResponseRequestId() throws IOException {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(jpeg(), MediaType.IMAGE_JPEG)
                        .header("X-Request-Id", "different-request-id")
                        .header("X-Model-Version", "VTO_V1"));

        assertError(
                VirtualFittingErrorCode.AI_INVALID_RESPONSE,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("AI 응답에 모델 버전이 없으면 잘못된 응답 오류")
    void rejectMissingModelVersion() throws IOException {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(jpeg(), MediaType.IMAGE_JPEG)
                        .header("X-Request-Id", REQUEST_ID));

        assertError(
                VirtualFittingErrorCode.AI_INVALID_RESPONSE,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("응답 Content-Type과 이미지 바이트가 JPEG가 아니면 거부")
    void rejectInvalidJpegBytes() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(new byte[]{1, 2, 3}, MediaType.IMAGE_JPEG)
                        .header("X-Request-Id", REQUEST_ID)
                        .header("X-Model-Version", "VTO_V1"));

        assertError(
                VirtualFittingErrorCode.AI_INVALID_RESPONSE,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("Content-Length가 10 MiB를 넘으면 응답 본문을 읽기 전에 거부")
    void rejectOversizedDeclaredResponseBeforeReadingBody() {
        AtomicInteger bytesRead = new AtomicInteger();
        server.expect(requestTo(URL)).andRespond(request -> {
            MockClientHttpResponse response = new MockClientHttpResponse(
                    syntheticStream(bytesRead), HttpStatus.OK
            );
            response.getHeaders().setContentType(MediaType.IMAGE_JPEG);
            response.getHeaders().setContentLength(10L * 1024 * 1024 + 1);
            response.getHeaders().set("X-Request-Id", REQUEST_ID);
            response.getHeaders().set("X-Model-Version", "VTO_V1");
            return response;
        });

        assertError(
                VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE,
                () -> client.generate(request())
        );
        assertEquals(0, bytesRead.get());
        server.verify();
    }

    @Test
    @DisplayName("Content-Length가 없어도 스트리밍 중 10 MiB 초과 응답을 거부")
    void rejectOversizedResponseWithoutContentLength() {
        AtomicInteger bytesRead = new AtomicInteger();
        server.expect(requestTo(URL)).andRespond(request -> {
            MockClientHttpResponse response = new MockClientHttpResponse(
                    syntheticStream(bytesRead), HttpStatus.OK
            );
            assertEquals(-1, response.getHeaders().getContentLength());
            response.getHeaders().setContentType(MediaType.IMAGE_JPEG);
            response.getHeaders().set("X-Request-Id", REQUEST_ID);
            response.getHeaders().set("X-Model-Version", "VTO_V1");
            return response;
        });

        assertError(
                VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE,
                () -> client.generate(request())
        );
        assertEquals(10 * 1024 * 1024 + 1, bytesRead.get());
        server.verify();
    }

    @Test
    @DisplayName("JPEG 해상도가 허용 한도를 넘으면 디코딩 전에 거부")
    void rejectExcessiveJpegDimensions() throws IOException {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(jpeg(8193, 1), MediaType.IMAGE_JPEG)
                        .header("X-Request-Id", REQUEST_ID)
                        .header("X-Model-Version", "VTO_V1"));

        assertError(
                VirtualFittingErrorCode.AI_INVALID_RESPONSE,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("AI의 UNSUPPORTED_GARMENT_CATEGORY 오류를 매핑")
    void mapUnsupportedCategoryError() {
        expectAiError(HttpStatus.UNPROCESSABLE_ENTITY, "UNSUPPORTED_GARMENT_CATEGORY");

        assertError(
                VirtualFittingErrorCode.UNSUPPORTED_GARMENT_CATEGORY,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("AI의 UNSUITABLE_IMAGE 오류를 매핑")
    void mapUnsuitableImageError() {
        expectAiError(HttpStatus.UNPROCESSABLE_ENTITY, "UNSUITABLE_IMAGE");

        assertError(
                VirtualFittingErrorCode.UNSUITABLE_FITTING_IMAGE,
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
        expectAiError(HttpStatus.GATEWAY_TIMEOUT, "VIRTUAL_FITTING_TIMEOUT");

        assertError(
                VirtualFittingErrorCode.VIRTUAL_FITTING_TIMEOUT,
                () -> client.generate(request())
        );
        server.verify();
    }

    @Test
    @DisplayName("요청 ID가 UUID 형식이 아니면 AI 호출 전 거부")
    void rejectInvalidRequestId() {
        VirtualFittingAiRequest invalidRequest = new VirtualFittingAiRequest(
                "not-a-uuid",
                image(new byte[]{1}, MediaType.IMAGE_JPEG_VALUE),
                List.of(new Garment(
                        101L,
                        "T_SHIRT",
                        image(new byte[]{2}, MediaType.IMAGE_JPEG_VALUE)
                ))
        );

        assertError(
                VirtualFittingErrorCode.INVALID_VIRTUAL_FITTING_REQUEST,
                () -> client.generate(invalidRequest)
        );
    }

    @Test
    @DisplayName("잘못된 상품 분류 코드는 AI 호출 전 거부")
    void rejectInvalidCategoryCode() {
        VirtualFittingAiRequest invalidRequest = new VirtualFittingAiRequest(
                REQUEST_ID,
                image(new byte[]{1}, MediaType.IMAGE_JPEG_VALUE),
                List.of(new Garment(
                        101L,
                        "DRESS_SKIRT",
                        image(new byte[]{2}, MediaType.IMAGE_JPEG_VALUE)
                ))
        );

        assertError(
                VirtualFittingErrorCode.UNSUPPORTED_GARMENT_CATEGORY,
                () -> client.generate(invalidRequest)
        );
    }

    @Test
    @DisplayName("10 MiB 초과 이미지 입력은 AI 호출 전 거부")
    void rejectOversizedImageBeforeSending() {
        VirtualFittingAiRequest oversizedRequest = new VirtualFittingAiRequest(
                REQUEST_ID,
                image(new byte[10 * 1024 * 1024 + 1], MediaType.IMAGE_JPEG_VALUE),
                List.of(new Garment(
                        101L,
                        "T_SHIRT",
                        image(new byte[]{2}, MediaType.IMAGE_JPEG_VALUE)
                ))
        );

        assertError(
                VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE,
                () -> client.generate(oversizedRequest)
        );
    }

    private VirtualFittingAiRequest request() {
        return new VirtualFittingAiRequest(
                REQUEST_ID,
                image(new byte[]{1, 2, 3}, MediaType.IMAGE_JPEG_VALUE),
                List.of(
                        new Garment(
                                101L,
                                "T_SHIRT",
                                image(new byte[]{4, 5}, MediaType.IMAGE_PNG_VALUE)
                        ),
                        new Garment(
                                205L,
                                "SLACKS",
                                image(new byte[]{6, 7}, "image/webp")
                        )
                )
        );
    }

    private Image image(byte[] bytes, String contentType) {
        return new Image(bytes, contentType);
    }

    private void expectAiError(HttpStatus status, String errorCode) {
        server.expect(requestTo(URL))
                .andRespond(withStatus(status)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"success":false,"error":{"code":"%s","message":"AI error"}}
                                """.formatted(errorCode)));
    }

    private byte[] jpeg() throws IOException {
        return jpeg(2, 2);
    }

    private byte[] jpeg(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", output);
        return output.toByteArray();
    }

    private InputStream syntheticStream(AtomicInteger bytesRead) {
        return new InputStream() {
            @Override
            public int read() {
                bytesRead.incrementAndGet();
                return 0;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) {
                bytesRead.addAndGet(length);
                java.util.Arrays.fill(buffer, offset, offset + length, (byte) 0);
                return length;
            }
        };
    }

    private void assertError(VirtualFittingErrorCode expected, Runnable action) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expected, exception.getErrorCode());
    }
}
