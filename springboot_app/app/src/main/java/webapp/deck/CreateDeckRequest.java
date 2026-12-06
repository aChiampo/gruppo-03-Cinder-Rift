package webapp.deck;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record CreateDeckRequest(String name, List<@NotNull @Valid DeckEntryRequest> entries) {
    public CreateDeckRequest {
        name = name == null ? null : name.trim();
    }
}
