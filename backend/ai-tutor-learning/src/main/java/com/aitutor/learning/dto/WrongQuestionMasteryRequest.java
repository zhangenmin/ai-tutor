package com.aitutor.learning.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record WrongQuestionMasteryRequest(
        @NotBlank @Pattern(regexp = "UNMASTERED|MASTERED")
        String masteryStatus
) {
}
