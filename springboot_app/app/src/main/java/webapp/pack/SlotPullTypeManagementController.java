package webapp.pack;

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

@RestController
@RequestMapping("/api/admin/slot-pull-types")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Slot distribution administration", description = "Admin-only rarity probability profiles")
public class SlotPullTypeManagementController {
    private final SlotPullTypeManagementService slotPullTypes;

    public SlotPullTypeManagementController(SlotPullTypeManagementService slotPullTypes) {
        this.slotPullTypes = slotPullTypes;
    }

    @GetMapping
    @Operation(summary = "List all slot pull type probability profiles")
    public List<SlotPullType> findAll() {
        return slotPullTypes.findAll();
    }

    @PostMapping
    @Operation(summary = "Create a slot pull type probability profile")
    public ResponseEntity<SlotPullType> create(@Valid @RequestBody SlotPullTypeWriteRequest request) {
        SlotPullType created = slotPullTypes.create(request);
        return ResponseEntity.created(URI.create("/api/admin/slot-pull-types/" + created.id())).body(created);
    }
}
