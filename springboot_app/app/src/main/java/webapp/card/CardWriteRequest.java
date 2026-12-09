package webapp.card;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import webapp.effect.CardEffectWriteRequest;

/** Complete editable card definition for the administrative catalog API. */
public record CardWriteRequest(
        @NotBlank String name,
        String description,
        @Positive Integer typeId,
        Integer energyCost,
        Integer power,
        @Positive Integer rarityId,
        Integer attack,
        Integer defense,
        @Positive Integer factionId,
        @Positive Integer expansionId,
        @NotNull List<@Valid CardArtworkWriteRequest> artworks,
        List<@NotNull @Valid CardEffectWriteRequest> effects) {

    public CardWriteRequest {
        effects = effects == null ? List.of() : List.copyOf(effects);
    }

    public CardWriteRequest(String name, String description, Integer typeId, Integer energyCost, Integer power,
            Integer rarityId, Integer attack, Integer defense, Integer factionId, Integer expansionId,
            List<CardArtworkWriteRequest> artworks) {
        this(name, description, typeId, energyCost, power, rarityId, attack, defense, factionId,
                expansionId, artworks, List.of());
    }
}
