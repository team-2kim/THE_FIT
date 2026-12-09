package com.theFit.global.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class JwtConfigTest {

    private final JwtConfig jwtConfig = new JwtConfig();

    private static final String TEST_SECRET =
            Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    @DisplayName("정상적인 JWT 비밀키 생성")
    void createSecretKey() {

        SecretKey secretKey =
                jwtConfig.jwtSecretKey(TEST_SECRET);

        assertNotNull(secretKey);
        assertEquals("HmacSHA256", secretKey.getAlgorithm());
        assertEquals(32, secretKey.getEncoded().length);
    }

    @Test
    @DisplayName("32바이트 미만의 비밀키 거절")
    void rejectShortSecretKey() {

        String shortSecret = Base64.getEncoder()
                .encodeToString(new byte[16]);

        assertThrows(
                IllegalArgumentException.class,
                () -> jwtConfig.jwtSecretKey(shortSecret)
        );
    }

    @Test
    @DisplayName("잘못된 Base64 비밀키 거절")
    void rejectInvalidBase64() {

        assertThrows(
                IllegalArgumentException.class,
                () -> jwtConfig.jwtSecretKey("invalid!!!")
        );
    }

    @Test
    @DisplayName("JWT Encoder 생성")
    void createJwtEncoder() {

        SecretKey secretKey =
                jwtConfig.jwtSecretKey(TEST_SECRET);

        assertNotNull(jwtConfig.jwtEncoder(secretKey));
    }

    @Test
    @DisplayName("JWT Decoder 생성")
    void createJwtDecoder() {

        SecretKey secretKey =
                jwtConfig.jwtSecretKey(TEST_SECRET);

        assertNotNull(
                jwtConfig.jwtDecoder(secretKey, "the-fit")
        );
    }
}