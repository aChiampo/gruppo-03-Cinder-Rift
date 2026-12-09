package webapp.card;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import webapp.effect.CardEffectRepository;
import webapp.effect.EffectParameterValidator;
import webapp.locking.TransactionLocks;
import webapp.trade.TradeCatalogProtection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CardImportValidatorTests {
    private final CardManagementRepository repository = mock(CardManagementRepository.class);
    private final CardEffectRepository effects = mock(CardEffectRepository.class);
    private final CardManagementService cards = new CardManagementService(repository, mock(CardCatalogRepository.class),
            mock(TransactionLocks.class), mock(TradeCatalogProtection.class), effects,
            new EffectParameterValidator());
    private final CardImportValidator validator = new CardImportValidator(cards, effects);

    @Test
    void resolvesCodesToCatalogIdsAndPreservesOrderedParameters() {
        when(effects.findIdByCode("ATTACK_BONUS")).thenReturn(java.util.Optional.of(73));
        when(effects.findCode(73)).thenReturn(java.util.Optional.of("ATTACK_BONUS"));
        var card = new CardWriteRequest("Scout", null, null, null, null, null, null, null, null, null, List.of());
        var row = new CardImportRow(2, card, List.of(
                new CardImportEffect("ATTACK_BONUS", java.util.Map.of("amount", 2)),
                new CardImportEffect("ATTACK_BONUS", java.util.Map.of("amount", -1))));
        var result = validator.validate(List.of(row, new CardImportRow(3, card, row.effects())));
        assertThat(result.getFirst().card().effects()).containsExactly(
                new webapp.effect.CardEffectWriteRequest(73, java.util.Map.of("amount", 2), 1),
                new webapp.effect.CardEffectWriteRequest(73, java.util.Map.of("amount", -1), 2));
        assertThat(result.get(1).card().effects()).isEqualTo(result.getFirst().card().effects());
        assertThat(card.effects()).isEmpty();
        verify(effects, times(1)).findIdByCode("ATTACK_BONUS");
        verify(repository, never()).create(any());
    }

    @Test
    void rejectsSupportedCodeMissingFromTheDatabaseBeforeWriting() {
        var card = new CardWriteRequest("Scout", null, null, null, null, null, null, null, null, null, List.of());
        var row = new CardImportRow(3, card, List.of(new CardImportEffect("ATTACK_BONUS", java.util.Map.of("amount", 2))));
        assertThatThrownBy(() -> validator.validate(List.of(row))).isInstanceOf(CardImportFailure.class)
                .satisfies(failure -> assertThat(((CardImportFailure) failure).getBody().getProperties())
                        .containsEntry("record", 3).containsEntry("field", "effects[0].effectCode"));
        verify(repository, never()).create(any());
    }

    @Test
    void reportsUnknownOrDeletedReferenceBeforeAnyWrite() {
        var card = new CardWriteRequest("Scout", null, 8, null, null, null, null, null, null, null, List.of());
        assertThatThrownBy(() -> validator.validate(List.of(new CardImportRow(3, card))))
                .isInstanceOf(CardImportFailure.class).satisfies(failure -> {
                    var error = (ResponseStatusException) failure;
                    assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(error.getBody().getProperties()).containsEntry("record", 3);
                    assertThat(error.getReason()).contains("typeId");
                });
        verify(repository, never()).create(any());
    }

    @Test
    void reportsUrlConflictWithCatalogIncludingDeletedCards() {
        var card = new CardWriteRequest("Scout", null, null, null, null, null, null, null, null, null,
                List.of(new CardArtworkWriteRequest("STANDARD", "/taken")));
        assertThatThrownBy(() -> validator.validate(List.of(new CardImportRow(2, card))))
                .isInstanceOf(CardImportFailure.class).satisfies(failure ->
                        assertThat(((CardImportFailure) failure).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(repository).artworkUrlAvailable("/taken", null);
        verify(repository, never()).create(any());
    }
}
