package webapp.card;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import webapp.effect.CardEffectRepository;
import webapp.effect.CardEffectWriteRequest;

/** Reuses catalog validation before any row in an import is persisted. */
@Service
public class CardImportValidator {
    private final CardManagementService cards;
    private final CardEffectRepository effects;

    public CardImportValidator(CardManagementService cards, CardEffectRepository effects) {
        this.cards = cards;
        this.effects = effects;
    }

    public List<CardImportRow> validate(List<CardImportRow> rows) {
        List<CardImportRow> validated = new ArrayList<>();
        Map<String, Integer> effectIds = new HashMap<>();
        for (CardImportRow row : rows) {
            CardWriteRequest request = resolveEffects(row, effectIds);
            try {
                cards.validate(request, null);
            } catch (ResponseStatusException failure) {
                throw new CardImportFailure(HttpStatus.valueOf(failure.getStatusCode().value()),
                        row.record(), null, failure.getReason());
            }
            validated.add(new CardImportRow(row.record(), request));
        }
        return List.copyOf(validated);
    }

    private CardWriteRequest resolveEffects(CardImportRow row, Map<String, Integer> ids) {
        if (row.effects().isEmpty()) return row.card();
        List<CardEffectWriteRequest> resolved = new ArrayList<>();
        for (int i = 0; i < row.effects().size(); i++) {
            CardImportEffect effect = row.effects().get(i);
            String field = "effects[" + i + "].effectCode";
            int id = ids.computeIfAbsent(effect.effectCode(), code -> effects.findIdByCode(code)
                    .orElseThrow(() -> new CardImportFailure(HttpStatus.BAD_REQUEST, row.record(), field,
                            "The effect code does not exist in this catalog")));
            resolved.add(new CardEffectWriteRequest(id, effect.parameters(), i + 1));
        }
        var card = row.card();
        return new CardWriteRequest(card.name(), card.description(), card.typeId(), card.energyCost(), card.power(),
                card.rarityId(), card.attack(), card.defense(), card.factionId(), card.expansionId(), card.artworks(), resolved);
    }
}
