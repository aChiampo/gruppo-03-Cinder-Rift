package webapp.card;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** ADMIN-only, atomic CSV creation; parsing completes before the write transaction. */
@RestController
@RequestMapping("/api/admin/cards/import")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Card administration")
public class CardImportController {
    private final CardCsvReader reader;
    private final CardImportService imports;

    public CardImportController(CardCsvReader reader, CardImportService imports) {
        this.reader = reader;
        this.imports = imports;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Import new cards from a UTF-8 CSV file",
            description = "ADMIN only. Part 'file': .csv, at most 1 MiB and 1000 cards. "
                    + "Exact header: name,description,typeId,energyCost,power,rarityId,attack,defense,factionId,"
                    + "expansionId,standardImageUrl,extendedArtImageUrl,fullArtImageUrl,alternateArtImageUrl. "
                    + "An optional final column 'effects' accepts a JSON array of {effectCode,parameters}; "
                    + "blank or [] means no effects. Array order sets executionOrder, starting at 1. "
                    + "Creates all rows atomically; repeated successful uploads create additional cards.")
    @ApiResponse(responseCode = "201", description = "Created count and generated card IDs in CSV order")
    @ApiResponse(responseCode = "400", description = "Missing file, malformed CSV, invalid value or catalog reference")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(responseCode = "409", description = "Duplicate artwork URL or catalog constraint conflict; no cards saved")
    @ApiResponse(responseCode = "413", description = "File exceeds the upload limit")
    @ApiResponse(responseCode = "415", description = "Multipart form data required")
    @ApiResponse(responseCode = "503", description = "Catalog guard is busy; no cards saved")
    public CardImportResult importCards(
            @Parameter(description = "CSV file using the card import template") @RequestPart("file") MultipartFile file) {
        return imports.importCards(reader.read(file));
    }
}
