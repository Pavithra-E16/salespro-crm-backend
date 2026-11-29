package com.salespro.crm.security;

import com.salespro.crm.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;

/**
 * Creates and reads JSON Web Tokens.
 *
 * A token is signed with HMAC-SHA256 using the secret from JWT_SECRET.
 * It is not encrypted: anyone can read its contents, but nobody can
 * change them without the secret. So the token carries identifying
 * information only, never anything confidential.
 */
@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);

    private static final String CLAIM_USER_ID = "uid";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_FULL_NAME = "name";

    /**
     * Appended to every secret-related startup failure.
     *
     * The note about precedence is there because it is the single most
     * confusing version of this error: the system environment variable
     * can be perfectly valid while an IDE run configuration quietly
     * supplies a placeholder that wins.
     */
    private static final String HOW_TO_FIX =
            "It must be a base64 or base64url encoded key of at least 32 bytes. "
                    + "Note that a value set in an IDE run configuration or in the shell overrides "
                    + "the system environment variable, so check there first. Generate a 512-bit key "
                    + "with (PowerShell):  "
                    + "$b = New-Object byte[] 64; "
                    + "[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); "
                    + "[Convert]::ToBase64String($b)";

    private final SecretKey key;
    private final JwtProperties properties;

    public JwtTokenProvider(JwtProperties properties) {
        this.properties = properties;
        this.key = buildKey(properties.secret());
    }

    /**
     * Fails fast at startup rather than at the first login if the secret
     * is missing or too short for HS256 (which needs at least 256 bits).
     *
     * Both base64 alphabets are accepted. Standard base64 uses '+' and
     * '/'; the URL-safe variant uses '-' and '_' instead. Key generators
     * differ on which they emit, and the decoded bytes are identical, so
     * rejecting one of them would be an arbitrary obstacle.
     */
    private SecretKey buildKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "app.jwt.secret is not set. Define the JWT_SECRET environment variable.");
        }

        String trimmed = secret.trim();
        byte[] keyBytes = decodeBase64(trimmed);

        if (keyBytes == null) {
            throw new IllegalStateException(
                    "JWT_SECRET is not valid base64. " + HOW_TO_FIX);
        }

        try {
            return Keys.hmacShaKeyFor(keyBytes);
        } catch (WeakKeyException ex) {
            throw new IllegalStateException(
                    "JWT_SECRET is too short: it decodes to " + keyBytes.length + " bytes ("
                            + (keyBytes.length * 8) + " bits). HS256 requires at least 32 bytes "
                            + "(256 bits). A value this short is usually a placeholder rather than a "
                            + "real key. " + HOW_TO_FIX, ex);
        }
    }

    /**
     * Returns the decoded bytes, or null if the value is neither
     * encoding. Standard base64 is tried first because that is what the
     * documented generator produces.
     *
     * DecodingException is JJWT's own type and extends JwtException, not
     * IllegalArgumentException, so it has to be caught by name.
     */
    private byte[] decodeBase64(String value) {
        try {
            return Decoders.BASE64.decode(value);
        } catch (DecodingException | IllegalArgumentException standardFailed) {
            try {
                byte[] urlSafe = Decoders.BASE64URL.decode(value);
                log.info("JWT_SECRET is base64url encoded; decoded {} bytes.", urlSafe.length);
                return urlSafe;
            } catch (DecodingException | IllegalArgumentException urlFailed) {
                return null;
            }
        }
    }

    /** Builds a signed token for a user who has just authenticated. */
    public String generateToken(CrmUserPrincipal principal) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(properties.expirationMs());

        return Jwts.builder()
                .issuer(properties.issuer())
                .subject(principal.getEmail())
                .claim(CLAIM_USER_ID, principal.getId())
                .claim(CLAIM_ROLE, principal.getRole().name())
                .claim(CLAIM_FULL_NAME, principal.getFullName())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(key)
                .compact();
    }

    public long getExpirationMs() {
        return properties.expirationMs();
    }

    /** The email the token was issued to, or null if the token is not usable. */
    public String extractEmail(String token) {
        Claims claims = parse(token);
        return claims == null ? null : claims.getSubject();
    }

    /**
     * Verifies the signature, issuer and expiry.
     * Returns null instead of throwing, because a bad token is an
     * expected condition on a public API, not an exceptional one.
     */
    public Claims parse(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(properties.issuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException ex) {
            log.debug("Rejected expired token for subject {}", ex.getClaims().getSubject());
            return null;
        } catch (JwtException | IllegalArgumentException ex) {
            // Wrong signature, tampered payload, wrong issuer, malformed string.
            log.debug("Rejected invalid token: {}", ex.getMessage());
            return null;
        }
    }
}
