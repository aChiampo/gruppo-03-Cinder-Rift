package webapp.deck;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record UpdateDeckRequest(String name,
        @NotNull List<@NotNull @Valid DeckEntryRequest> entries,
        @JsonProperty("isChallengeable") Boolean challengeable) {
    public UpdateDeckRequest {
        name = name == null ? null : name.trim();
        challengeable = Boolean.TRUE.equals(challengeable);
    }
}
