package webapp.deck;

import jakarta.validation.constraints.NotNull;

public record UpdateDeckNameRequest(@NotNull String name) {
    public UpdateDeckNameRequest {
        name = name == null ? null : name.trim();
    }
}

