package dev.forkful.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    /** Admins are never created through public sign-up. */
    public enum SignupRole { CUSTOMER, OWNER }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotBlank @Size(max = 80) String fullName,
            @NotNull SignupRole role) {}

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record UserView(UUID id, String email, String fullName, Role role) {
        static UserView of(User u) {
            return new UserView(u.getId(), u.getEmail(), u.getFullName(), u.getRole());
        }
    }

    /** The refresh token travels only in its cookie, never in the body. */
    public record TokenResponse(String accessToken, long expiresIn, UserView user) {}

    /** Internal result: what the controller needs to answer and set the cookie. */
    public record Session(TokenResponse response, String refreshToken) {}
}
