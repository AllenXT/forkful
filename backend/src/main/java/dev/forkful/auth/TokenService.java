package dev.forkful.auth;

import dev.forkful.config.ForkfulProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Issues the two kinds of credentials:
 * <ul>
 *   <li>access token: a short-lived (15 min) signed JWT sent as
 *       {@code Authorization: Bearer}. Stateless: any instance can verify it
 *       without a database lookup.</li>
 *   <li>refresh token: a long-lived random string kept in an httpOnly cookie
 *       and stored hashed, so it can be rotated and revoked.</li>
 * </ul>
 */
@Service
public class TokenService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JwtEncoder encoder;
    private final ForkfulProperties props;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, ForkfulProperties props, Clock clock) {
        this.encoder = encoder;
        this.props = props;
        this.clock = clock;
    }

    public String accessToken(User user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("forkful")
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.jwt().accessTokenTtl()))
                .claim("role", user.getRole().name())
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long accessTokenTtlSeconds() {
        return props.jwt().accessTokenTtl().toSeconds();
    }

    /** 256 random bits, URL-safe. */
    public String newRefreshTokenValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public RefreshToken refreshTokenEntity(UUID userId, UUID familyId, String value) {
        Instant now = clock.instant();
        return new RefreshToken(UUID.randomUUID(), userId, familyId, hash(value),
                now.plus(props.jwt().refreshTokenTtl()), now);
    }
}
