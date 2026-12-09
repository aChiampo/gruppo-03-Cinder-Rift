package webapp.catalog;

import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import webapp.card.CardReference;

@Service
public class AdminCatalogService {
    private final AdminCatalogRepository catalog;

    public AdminCatalogService(AdminCatalogRepository catalog) {
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public CatalogLookups lookups() {
        return new CatalogLookups(catalog.findFactions(), catalog.findTypes(),
                catalog.findRarityReferences(), catalog.findExpansionReferences());
    }

    @Transactional(readOnly = true)
    public java.util.List<ExpansionItem> expansions() {
        return catalog.findExpansions();
    }

    @Transactional
    public CardReference createExpansion(ExpansionWriteRequest request) {
        ExpansionWriteRequest normalized = new ExpansionWriteRequest(normalizeCode(request.code()), request.name(),
                request.releasedAt(), request.isActive() == null ? true : request.isActive(),
                request.urlExpansionIcon());
        return catalog.insertExpansion(normalized).reference();
    }

    @Transactional(readOnly = true)
    public java.util.List<RarityItem> rarities() {
        return catalog.findRarities();
    }

    @Transactional
    public RarityItem createRarity(RarityWriteRequest request) {
        return catalog.insertRarity(new RarityWriteRequest(normalizeCode(request.code()), request.name(),
                request.orderIndex()));
    }

    private static String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }
}
