package dev.forkful.auth;

import dev.forkful.auth.AuthDtos.LoginRequest;
import dev.forkful.auth.AuthDtos.RegisterRequest;
import dev.forkful.auth.AuthDtos.Session;
import dev.forkful.auth.AuthDtos.TokenResponse;
import dev.forkful.auth.AuthDtos.UserView;
import dev.forkful.common.ApiException;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;
    private final Clock clock;
    /** Compared against when the email is unknown, so timing does not reveal which emails exist. */
    private final String dummyHash;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder, TokenService tokens, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("not-a-real-password");
    }

    @Transactional
    public Session register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("email_taken", "An account with this email already exists.");
        }
        User user;
        try {
            user = users.saveAndFlush(new User(email, passwordEncoder.encode(req.password()),
                    req.fullName().trim(), Role.valueOf(req.role().name())));
        } catch (DataIntegrityViolationException e) { // lost a race with a concurrent sign-up
            throw ApiException.conflict("email_taken", "An account with this email already exists.");
        }
        return startSession(user);
    }

    @Transactional
    public Session login(LoginRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        User user = users.findByEmail(email).orElse(null);
        boolean ok = passwordEncoder.matches(req.password(), user != null ? user.getPasswordHash() : dummyHash);
        if (user == null || !ok) {
            throw ApiException.unauthorized("Wrong email or password.");
        }
        return startSession(user);
    }

    /**
     * Rotation with reuse detection: every refresh revokes the presented token
     * and issues a new one in the same family. If a revoked token shows up
     * again, it was copied (stolen) at some point, so the whole family is
     * revoked and both the thief and the victim must log in again.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Session refresh(String presented) {
        if (presented == null || presented.isBlank()) throw ApiException.unauthorized("No refresh token.");
        RefreshToken current = refreshTokens.findByTokenHash(TokenService.hash(presented))
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token."));
        var now = clock.instant();
        if (current.isRevoked()) {
            log.warn("Refresh token reuse detected; revoking family {}", current.getFamilyId());
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw ApiException.unauthorized("Session expired. Please log in again.");
        }
        if (current.getExpiresAt().isBefore(now)) {
            throw ApiException.unauthorized("Session expired. Please log in again.");
        }
        current.revoke(now);
        User user = users.findById(current.getUserId())
                .orElseThrow(() -> ApiException.unauthorized("Account no longer exists."));
        return issue(user, current.getFamilyId());
    }

    @Transactional
    public void logout(String presented) {
        if (presented == null) return;
        refreshTokens.findByTokenHash(TokenService.hash(presented))
                .ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), clock.instant()));
    }

    @Transactional(readOnly = true)
    public UserView me(UUID userId) {
        return users.findById(userId).map(UserView::of).orElseThrow(() -> ApiException.notFound("User"));
    }

    private Session startSession(User user) {
        return issue(user, UUID.randomUUID());
    }

    private Session issue(User user, UUID familyId) {
        String refresh = tokens.newRefreshTokenValue();
        refreshTokens.save(tokens.refreshTokenEntity(user.getId(), familyId, refresh));
        var response = new TokenResponse(tokens.accessToken(user), tokens.accessTokenTtlSeconds(), UserView.of(user));
        return new Session(response, refresh);
    }
}
