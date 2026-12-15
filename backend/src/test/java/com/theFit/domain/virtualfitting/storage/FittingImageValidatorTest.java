package com.theFit.domain.virtualfitting.storage;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FittingImageValidatorTest {
    private final FittingImageValidator validator = new FittingImageValidator();

    @Test
    void detectsJpegPngAndWebpFromBinarySignatures() {
        assertEquals("image/jpeg", validator.validate(jpeg(), "image/jpeg"));
        assertEquals("image/png", validator.validate(png(), null));
        assertEquals("image/webp", validator.validate(webp(), null));
    }

    @Test
    void rejectsContentTypeMismatchAndUnknownFormat() {
        assertCode(VirtualFittingErrorCode.INVALID_FITTING_IMAGE,
                () -> validator.validate(png(), "image/jpeg"));
        assertCode(VirtualFittingErrorCode.INVALID_FITTING_IMAGE,
                () -> validator.validate(new byte[]{1, 2, 3}, null));
    }

    private byte[] jpeg() {
        return new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff};
    }

    private byte[] png() {
        return new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
    }

    private byte[] webp() {
        return new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
    }

    private void assertCode(VirtualFittingErrorCode expected, Runnable action) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expected, exception.getErrorCode());
    }
}
