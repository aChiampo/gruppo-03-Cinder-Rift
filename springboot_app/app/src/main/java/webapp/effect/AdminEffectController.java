package webapp.effect;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/admin/effects")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Card effect administration", description = "Admin-only card effect definitions")
public class AdminEffectController {
    private final CardEffectRepository effects;

    public AdminEffectController(CardEffectRepository effects) {
        this.effects = effects;
    }

    @GetMapping
    @Operation(summary = "List effect definitions and supported parameter specifications")
    public List<EffectDefinition> findAll() {
        return effects.findAll();
    }
}
