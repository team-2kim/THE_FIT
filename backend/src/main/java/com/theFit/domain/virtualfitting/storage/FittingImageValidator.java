package com.theFit.domain.virtualfitting.storage;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.util.Arrays;

@Component
public class FittingImageValidator {
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
    };

    public String validate(byte[] bytes, String expectedContentType) {
        if (bytes == null || bytes.length == 0) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_FITTING_IMAGE);
        }
        String detectedType = detectType(bytes);
        if (detectedType == null) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_FITTING_IMAGE);
        }
        if (expectedContentType != null
                && !detectedType.equalsIgnoreCase(expectedContentType.trim())) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_FITTING_IMAGE);
        }
        return detectedType;
    }

    private String detectType(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (bytes.length >= PNG_SIGNATURE.length
                && Arrays.equals(Arrays.copyOf(bytes, PNG_SIGNATURE.length), PNG_SIGNATURE)) {
            return "image/png";
        }
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I'
                && bytes[2] == 'F' && bytes[3] == 'F' && bytes[8] == 'W'
                && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        return null;
    }
}
