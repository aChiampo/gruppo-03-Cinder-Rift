package webapp.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record RarityWriteRequest(
        @NotBlank String code,
        @NotBlank String name,
        @Positive Integer orderIndex) {
}
