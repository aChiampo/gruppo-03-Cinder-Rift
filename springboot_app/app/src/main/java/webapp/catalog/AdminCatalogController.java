package webapp.catalog;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import webapp.card.CardReference;

@RestController
@RequestMapping("/api/admin")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Catalog administration", description = "Admin-only catalog references")
public class AdminCatalogController {
    private final AdminCatalogService catalog;

    public AdminCatalogController(AdminCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/catalog-lookups")
    @Operation(summary = "List active catalog references for administrative forms")
    public CatalogLookups lookups() {
        return catalog.lookups();
    }

    @GetMapping("/expansions")
    @Operation(summary = "List active expansions")
    public List<ExpansionItem> expansions() {
        return catalog.expansions();
    }

    @PostMapping("/expansions")
    @Operation(summary = "Create an expansion")
    public ResponseEntity<CardReference> createExpansion(@Valid @RequestBody ExpansionWriteRequest request) {
        CardReference created = catalog.createExpansion(request);
        return ResponseEntity.created(URI.create("/api/admin/expansions/" + created.id())).body(created);
    }

    @GetMapping("/rarities")
    @Operation(summary = "List active rarities")
    public List<RarityItem> rarities() {
        return catalog.rarities();
    }

    @PostMapping("/rarities")
    @Operation(summary = "Create a rarity")
    public ResponseEntity<RarityItem> createRarity(@Valid @RequestBody RarityWriteRequest request) {
        RarityItem created = catalog.createRarity(request);
        return ResponseEntity.created(URI.create("/api/admin/rarities/" + created.id())).body(created);
    }
}
