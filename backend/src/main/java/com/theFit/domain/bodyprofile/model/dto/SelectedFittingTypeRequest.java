package com.theFit.domain.bodyprofile.model.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record SelectedFittingTypeRequest(

        @NotNull
        @Pattern(regexp = "STRAIGHT|WAVE|NATURAL")
        String selectedFittingType

) {
}
