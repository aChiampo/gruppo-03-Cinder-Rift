package webapp.pack;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SlotPullTypeWriteRequest(
        @NotBlank String description,
        @JsonProperty("pull_rates") @NotEmpty List<@NotNull @Valid RateWriteRequest> pullRates) {

    public record RateWriteRequest(
            @JsonProperty("id_rarity") @Positive Integer rarityId,
            @JsonProperty("rarity_code") String rarityCode,
            @NotNull BigDecimal probability) {
    }
}
