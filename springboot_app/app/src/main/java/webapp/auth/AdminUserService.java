package webapp.auth;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import webapp.card.CardPage;

/** Applies administrator-only user search, role, and deletion rules. */
@Service
class AdminUserService {
    private final AccountRepository accounts;
    private final AdminUserRepository users;
    private final AuthenticationService authentication;

    AdminUserService(AccountRepository accounts, AdminUserRepository users, AuthenticationService authentication) {
        this.accounts = accounts;
        this.users = users;
        this.authentication = authentication;
    }

    @Transactional(readOnly = true)
    CardPage<AdminUserItem> findUsers(String query, String role, boolean includeDeleted, int page, int size) {
        if (role != null && !role.equals("USER") && !role.equals("ADMIN")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be USER or ADMIN");
        }
        return users.findUsers(query, role, includeDeleted, page, size);
    }

    @Transactional
    AdminUserItem changeRole(UserProfile caller, int userId, String role) {
        if (userId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User ID must be positive");
        }
        if (!role.equals("USER") && !role.equals("ADMIN")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be USER or ADMIN");
        }
        accounts.lockAdministratorRole();
        var locked = users.lockActiveUsers(caller.id(), userId);
        AdminUserItem currentCaller = locked.stream()
                .filter(account -> account.id() == caller.id())
                .filter(account -> "ADMIN".equals(account.role()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Administrator access is no longer active"));
        AdminUserItem current = locked.stream()
                .filter(account -> account.id() == userId)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (currentCaller.id() == userId && !current.role().equals(role)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Administrators cannot change their own role");
        }
        if ("ADMIN".equals(current.role()) && "USER".equals(role)
                && accounts.countActiveAdministrators() <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The last active administrator cannot be demoted");
        }
        if (!current.role().equals(role)) {
            users.updateRole(userId, role);
        }
        return users.findById(userId)
                .orElseThrow(() -> new IllegalStateException("The updated user is missing"));
    }

    void deleteAccount(UserProfile caller, int userId) {
        authentication.deleteAccountPreservingLastAdmin(caller, userId);
    }
}
