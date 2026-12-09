package webapp.catalog;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;

public record ExpansionWriteRequest(
        @NotBlank String code,
        @NotBlank String name,
        LocalDate releasedAt,
        Boolean isActive,
        String urlExpansionIcon) {
}
