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
    private final CardManagementService cards = new CardManagementService(repository, mock(CardCatalogRepository.class),
            mock(TransactionLocks.class), mock(TradeCatalogProtection.class), mock(CardEffectRepository.class),
            mock(EffectParameterValidator.class));
    private final CardImportValidator validator = new CardImportValidator(cards);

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
