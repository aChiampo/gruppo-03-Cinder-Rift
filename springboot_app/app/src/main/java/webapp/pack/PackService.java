package webapp.pack;

import java.util.HashSet;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import webapp.locking.TransactionLocks;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import webapp.card.CardCatalogRepository;

/** Manages definitions and reconciles ownership and mercy on administrative changes. */
@Service
public class PackService {
    private final TransactionLocks locks;
    private final PackRepository packs;
    private final CardCatalogRepository cards;
    private final JsonMapper json;
    private final PackConfigurationValidationService configuration;

    public PackService(PackRepository packs, CardCatalogRepository cards, JsonMapper json,
            PackConfigurationValidationService configuration, TransactionLocks locks) {
        this.packs = packs;
        this.locks = locks;
        this.cards = cards;
        this.json = json;
        this.configuration = configuration;
    }

    @Transactional(readOnly = true)
    public List<PackView> list(boolean includeUnavailable) {
        locks.catalogUse();
        return packs.findAll(includeUnavailable);
    }

    @Transactional(readOnly = true)
    public PackView getVisible(int id, boolean includeUnavailable) {
        locks.catalogUse();
        PackView pack = get(id);
        if (!includeUnavailable && !pack.definition().acquirable()) {
            throw failure(HttpStatus.NOT_FOUND, "Pack not found");
        }
        return pack;
    }

    @Transactional(readOnly = true)
    public PackView get(int id) {
        locks.catalogUse();
        return packs.findById(id).orElseThrow(() -> failure(HttpStatus.NOT_FOUND, "Pack not found"));
    }

    @Transactional
    public PackView create(PackWriteRequest request) {
        locks.catalogChange();
        validate(request);
        return get(packs.create(request));
    }

    @Transactional
    public PackView replace(int id, PackWriteRequest request) {
        locks.catalogChange();
        lock(id);
        validate(request);
        packs.update(id, request);
        packs.clearMercy(id);
        return get(id);
    }

    @Transactional
    public void delete(int id) {
        locks.catalogChange();
        lock(id);
        var owners = packs.owners(id);
        locks.users(owners);
        locks.inventories(owners);
        packs.refundAndRemoveOwnership(id);
        packs.clearMercy(id);
        packs.delete(id);
    }

    private void lock(int id) {
        if (!packs.lock(id)) throw failure(HttpStatus.NOT_FOUND, "Pack not found");
    }

    private void validate(PackWriteRequest pack) {
        if (!packs.artworkPullRatesExist(pack.artworkPullRatesId())) {
            throw failure(HttpStatus.BAD_REQUEST, "Unknown id_artwork_pull_rates");
        }
        if (pack.mercyRarity() != null && !packs.rarityExists(pack.mercyRarity())) {
            throw failure(HttpStatus.BAD_REQUEST, "Unknown or deleted mercy_rarity");
        }
        validateCodes("factions", pack.allowedFactions());
        validateCodes("card_types", pack.allowedTypes());
        validateCodes("expansions", pack.allowedExpansions());
        validateCodes("rarities", pack.allowedRarities());
        requireCode("rarities", pack.description().grantedRarity());
        requireCode("rarities", pack.description().bestPullRarity());
        if (pack.description().grantedNumber() > pack.description().cardNumber()) {
            throw failure(HttpStatus.BAD_REQUEST, "granted_number cannot exceed card_number");
        }
        if (pack.packSlots().size() != pack.description().cardNumber()) {
            throw failure(HttpStatus.BAD_REQUEST, "pack_slots must contain one type ID per card_number");
        }
        // Lock in a stable order; repeated IDs represent distinct slots using the same type.
        var typeIds = new java.util.ArrayList<>(pack.packSlots());
        if (pack.mercySlotPullType() != null) typeIds.add(pack.mercySlotPullType());
        for (int typeId : typeIds.stream().distinct().sorted().toList()) {
            if (!packs.lockValidSlotPullType(typeId)) {
                throw failure(HttpStatus.BAD_REQUEST, "Unknown or invalid slot pull type");
            }
        }
        configuration.validateForWrite(pack);
        var preview = pack.description().examplePull();
        if (preview.size() != pack.description().cardNumber()) {
            throw failure(HttpStatus.BAD_REQUEST, "example_pull must contain card1 through cardN for card_number");
        }
        for (int index = 1; index <= preview.size(); index++) {
            JsonNode card = preview.get("card" + index);
            if (card == null || !card.isObject() || !card.path("id").isIntegralNumber()
                    || !card.path("id").canConvertToInt() || card.path("id").asInt() <= 0) {
                throw failure(HttpStatus.BAD_REQUEST, "Each preview entry must be a complete F04 catalog card");
            }
            var current = cards.findById(card.path("id").asInt())
                    .orElseThrow(() -> failure(HttpStatus.BAD_REQUEST, "Unknown or deleted preview card"));
            if (!json.valueToTree(current).equals(card)) {
                throw failure(HttpStatus.BAD_REQUEST, "Preview cards must match the complete current F04 representation");
            }
        }
    }

    private void validateCodes(String table, List<String> codes) {
        if (new HashSet<>(codes).size() != codes.size()) {
            throw failure(HttpStatus.BAD_REQUEST, "Catalog filters cannot contain duplicate codes");
        }
        for (String code : codes) requireCode(table, code);
    }

    private void requireCode(String table, String code) {
        if (!packs.referenceExists(table, code)) {
            throw failure(HttpStatus.BAD_REQUEST, "Unknown or deleted " + table + " code");
        }
    }

    private static ResponseStatusException failure(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
