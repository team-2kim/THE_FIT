package com.theFit.domain.virtualfitting.storage;

import com.theFit.global.config.S3Config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        classes = {
                S3Config.class,
                VirtualFittingImageStorage.class
        },
        properties = {
                "spring.config.import=file:../infra/.env[.properties]"
        }
)
@EnabledIfEnvironmentVariable(
        named = "RUN_S3_TEST",
        matches = "true"
)
class VirtualFittingImageStorageIntegrationTest {

    @Autowired
    private VirtualFittingImageStorage imageStorage;

    @Test
    @DisplayName("실제 S3 상품 이미지 다운로드 성공")
    void downloadProductImageSuccess() throws IOException {

        String imageKey =
                "musinsa/1457560/"
                        + "5d1d94408e954a250e3bd565e0a06ede57fe235101e515237ed82ba410515e04.jpg";

        byte[] imageBytes =
                imageStorage.downloadProductImage(imageKey);

        assertNotNull(imageBytes);
        assertTrue(imageBytes.length > 0);
        assertTrue(imageBytes.length <= 10 * 1024 * 1024);

        BufferedImage image = ImageIO.read(
                new ByteArrayInputStream(imageBytes)
        );

        assertNotNull(image);

        System.out.println("===== S3 다운로드 테스트 =====");
        System.out.println("파일 크기: " + imageBytes.length + " bytes");
        System.out.println("이미지 너비: " + image.getWidth());
        System.out.println("이미지 높이: " + image.getHeight());
        System.out.println("S3 이미지 다운로드 성공");
    }
}