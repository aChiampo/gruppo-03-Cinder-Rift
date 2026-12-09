package webapp.pack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import webapp.card.CardReference;

@Service
public class SlotPullTypeManagementService {
    private static final BigDecimal MAX_PROBABILITY = new BigDecimal("100.0000");

    private final SlotPullTypeManagementRepository repository;

    public SlotPullTypeManagementService(SlotPullTypeManagementRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<SlotPullType> findAll() {
        return repository.findAll();
    }

    @Transactional
    public SlotPullType create(SlotPullTypeWriteRequest request) {
        List<ResolvedRate> rates = resolveRates(request.pullRates());
        BigDecimal total = BigDecimal.ZERO.setScale(4);
        for (ResolvedRate rate : rates) total = total.add(rate.probability());
        if (total.compareTo(MAX_PROBABILITY) != 0) {
            throw invalid("Slot pull probabilities must total exactly 100.0000.");
        }

        int id = repository.insertSlotPullType(request.description().trim());
        for (ResolvedRate rate : rates) {
            if (rate.probability().signum() > 0) {
                repository.insertRate(id, rate.rarity().id(), rate.probability());
            }
        }
        return repository.findById(id)
                .orElseThrow(() -> new IllegalStateException("Created slot pull type could not be read."));
    }

    private List<ResolvedRate> resolveRates(List<SlotPullTypeWriteRequest.RateWriteRequest> requestedRates) {
        Set<Integer> rarityIds = new HashSet<>();
        List<ResolvedRate> resolved = new ArrayList<>(requestedRates.size());
        for (SlotPullTypeWriteRequest.RateWriteRequest requested : requestedRates) {
            if ((requested.rarityId() == null) == (requested.rarityCode() == null
                    || requested.rarityCode().isBlank())) {
                throw invalid("Each pull rate must specify exactly one of id_rarity or rarity_code.");
            }
            CardReference rarity;
            if (requested.rarityId() != null) {
                rarity = repository.findActiveRarity(requested.rarityId())
                        .orElseThrow(() -> invalid("Unknown or deleted rarity ID."));
            } else {
                String code = requested.rarityCode().trim().toUpperCase(Locale.ROOT);
                rarity = repository.findActiveRarity(code)
                        .orElseThrow(() -> invalid("Unknown or deleted rarity code."));
            }
            if (!rarityIds.add(rarity.id())) throw invalid("Pull rates cannot repeat a rarity.");

            BigDecimal probability = requested.probability();
            if (probability.signum() < 0 || probability.compareTo(MAX_PROBABILITY) > 0) {
                throw invalid("Each probability must be between 0 and 100.");
            }
            try {
                probability = probability.setScale(4, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException exception) {
                throw invalid("Probabilities may have at most four decimal places.");
            }
            resolved.add(new ResolvedRate(rarity, probability));
        }
        return List.copyOf(resolved);
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record ResolvedRate(CardReference rarity, BigDecimal probability) {
    }
}
