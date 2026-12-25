package com.dellivery.ndrrescue.customerchat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerMessageRequest(
        @NotBlank
        @Size(max = 2000)
        String message,
        @Pattern(
                regexp = "(?i:en|hi|ta)",
                message = "Unsupported language. Use en, hi or ta."
        )
        String preferredLanguage
) {
}
