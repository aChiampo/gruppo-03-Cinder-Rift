package webapp.user;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Public profile and relationship state for a nickname search result. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record UserSearchItem(int userId, String nickname, String iconUrl, String relationship) {
}

