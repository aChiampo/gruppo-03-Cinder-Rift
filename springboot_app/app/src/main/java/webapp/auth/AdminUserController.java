package webapp.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import webapp.card.CardPage;

/** Administrative endpoints for user accounts. */
@RestController
@RequestMapping("/api/admin/users")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "User administration", description = "Admin-only user account management")
public class AdminUserController {
    private final AdminUserService users;

    AdminUserController(AdminUserService users) {
        this.users = users;
    }

    @GetMapping
    @Operation(summary = "List users with search filters and pagination")
    public CardPage<AdminUserItem> list(
            @RequestParam(required = false) @Size(max = 100) String query,
            @RequestParam(required = false) @Pattern(regexp = "USER|ADMIN") String role,
            @RequestParam(defaultValue = "false") boolean includeDeleted,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return users.findUsers(query, role, includeDeleted, page, size);
    }

    @PatchMapping("/{userId}/role")
    @Operation(summary = "Change an active user's role")
    public AdminUserItem changeRole(
            @Parameter(hidden = true) @AuthenticationPrincipal UserProfile caller,
            @PathVariable @Positive int userId,
            @Valid @RequestBody AdminUserRoleRequest request) {
        return users.changeRole(caller, userId, request.role());
    }

    @DeleteMapping("/{userId}")
    @Operation(summary = "Logically delete an account using the F01 cleanup flow")
    public ResponseEntity<Void> delete(
            @Parameter(hidden = true) @AuthenticationPrincipal UserProfile caller,
            @PathVariable @Positive int userId) {
        users.deleteAccount(caller, userId);
        return ResponseEntity.noContent().build();
    }

    public record AdminUserRoleRequest(@NotBlank @Pattern(regexp = "USER|ADMIN") String role) {
    }
}
