package dev.forkful.auth;

import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** The authenticated caller, read from the verified access token. */
public record CurrentUser(UUID id, Role role) {
    public static CurrentUser of(Jwt jwt) {
        return new CurrentUser(UUID.fromString(jwt.getSubject()), Role.valueOf(jwt.getClaimAsString("role")));
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
