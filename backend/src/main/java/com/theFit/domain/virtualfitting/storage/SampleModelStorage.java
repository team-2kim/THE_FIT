package com.theFit.domain.virtualfitting.storage;

import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

@Component
public class SampleModelStorage {
    private static final Map<String, String> FILENAMES = Map.of(
            "STRAIGHT", "straight-model.png",
            "WAVE", "wave-model.png",
            "NATURAL", "natural-model.png"
    );

    public static boolean supports(String bodyType) {
        return bodyType != null && FILENAMES.containsKey(bodyType);
    }

    public static String publicUrl(String bodyType) {
        return supports(bodyType) ? "/images/" + FILENAMES.get(bodyType) : null;
    }

    public byte[] read(String bodyType) {
        if (!supports(bodyType)) {
            throw new BusinessException(VirtualFittingErrorCode.MEMBER_IMAGE_NOT_FOUND);
        }
        try (var input = new ClassPathResource("fitting-models/" + FILENAMES.get(bodyType)).getInputStream()) {
            byte[] bytes = input.readNBytes(10 * 1024 * 1024 + 1);
            if (bytes.length > 10 * 1024 * 1024) {
                throw new BusinessException(VirtualFittingErrorCode.FITTING_IMAGE_TOO_LARGE);
            }
            return bytes;
        } catch (IOException e) {
            throw new BusinessException(VirtualFittingErrorCode.SAMPLE_MODEL_NOT_FOUND);
        }
    }
}
