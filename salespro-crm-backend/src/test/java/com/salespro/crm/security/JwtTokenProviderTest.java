package com.salespro.crm.security;

import com.salespro.crm.config.JwtProperties;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.Role;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Token minting and, more importantly, token rejection.
 *
 * The forgery tests are the point of this class: a signature check that
 * silently passes would hand an attacker any role they ask for.
 */
class JwtTokenProviderTest {

    /** 512 bits of base64, test-only. */
    private static final String SECRET =
            Base64.getEncoder().encodeToString(
                    "test-only-secret-key-for-unit-tests-not-for-production-0123456789".getBytes());

    /** A different key of the same length, for forgery attempts. */
    private static final String OTHER_SECRET =
            Base64.getEncoder().encodeToString(
                    "another-key-entirely-for-forging-tokens-in-tests-9876543210abcdef".getBytes());

    private static final String ISSUER = "salespro-crm-test";

    private JwtTokenProvider provider;
    private CrmUserPrincipal salesPrincipal;

    @BeforeEach
    void setUp() {
        provider = new JwtTokenProvider(new JwtProperties(SECRET, 3_600_000L, ISSUER));
        salesPrincipal = new CrmUserPrincipal(User.builder()
                .id(2L).fullName("Ravi Kumar").email("ravi@salespro.com")
                .password("irrelevant").role(Role.SALES).active(true).build());
    }

    // ---------------- minting ----------------

    @Test
    @DisplayName("a freshly minted token round-trips")
    void roundTrip() {
        String token = provider.generateToken(salesPrincipal);

        assertThat(provider.extractEmail(token)).isEqualTo("ravi@salespro.com");

        Claims claims = provider.parse(token);
        assertThat(claims).isNotNull();
        assertThat(claims.getIssuer()).isEqualTo(ISSUER);
        assertThat(claims.get("uid", Integer.class)).isEqualTo(2);
        assertThat(claims.get("role", String.class)).isEqualTo("SALES");
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
    }

    @Test
    @DisplayName("carries no password material")
    void noPasswordInToken() {
        String token = provider.generateToken(salesPrincipal);
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]));

        // The token is signed, not encrypted: anyone can read the payload.
        assertThat(payload).doesNotContain("password");
        assertThat(payload).doesNotContain("$2a$");
        assertThat(payload).doesNotContain("irrelevant");
    }

    // ---------------- rejection ----------------

    @Test
    @DisplayName("rejects a token re-signed with a different key")
    void rejectsForgedSignature() {
        JwtTokenProvider attacker =
                new JwtTokenProvider(new JwtProperties(OTHER_SECRET, 3_600_000L, ISSUER));
        String forged = attacker.generateToken(salesPrincipal);

        assertThat(provider.parse(forged)).isNull();
        assertThat(provider.extractEmail(forged)).isNull();
    }

    @Test
    @DisplayName("rejects a token whose payload was edited to escalate the role")
    void rejectsPrivilegeEscalation() {
        String token = provider.generateToken(salesPrincipal);
        String[] parts = token.split("\\.");

        String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
        String escalated = payload.replace("\"role\":\"SALES\"", "\"role\":\"ADMIN\"");
        assertThat(escalated).isNotEqualTo(payload);

        String tampered = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(escalated.getBytes())
                + "." + parts[2];

        // The classic attack: keep the signature, rewrite the claims.
        assertThat(provider.parse(tampered)).isNull();
    }

    @Test
    @DisplayName("rejects an alg=none token with the signature stripped")
    void rejectsAlgNone() {
        String token = provider.generateToken(salesPrincipal);
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\"}".getBytes());
        String unsigned = header + "." + token.split("\\.")[1] + ".";

        assertThat(provider.parse(unsigned)).isNull();
    }

    @Test
    @DisplayName("rejects a token issued by someone else")
    void rejectsWrongIssuer() {
        JwtTokenProvider otherIssuer =
                new JwtTokenProvider(new JwtProperties(SECRET, 3_600_000L, "some-other-app"));
        String token = otherIssuer.generateToken(salesPrincipal);

        // Same signing key, different issuer: still refused.
        assertThat(provider.parse(token)).isNull();
    }

    @Test
    @DisplayName("rejects an expired token")
    void rejectsExpired() {
        JwtTokenProvider expiring =
                new JwtTokenProvider(new JwtProperties(SECRET, -1_000L, ISSUER));
        String alreadyExpired = expiring.generateToken(salesPrincipal);

        assertThat(provider.parse(alreadyExpired)).isNull();
    }

    @Test
    @DisplayName("rejects malformed input without throwing")
    void rejectsGarbage() {
        // A bad token is an expected condition on a public API, so the
        // provider returns null rather than throwing.
        assertThat(provider.parse("not.a.token")).isNull();
        assertThat(provider.parse("")).isNull();
        assertThat(provider.parse("onlyonepart")).isNull();
        assertThat(provider.extractEmail("garbage")).isNull();
    }

    // ---------------- configuration ----------------

    @Test
    @DisplayName("fails fast when the secret is missing")
    void missingSecretFailsAtStartup() {
        assertThatThrownBy(() -> new JwtTokenProvider(new JwtProperties(null, 1000L, ISSUER)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        assertThatThrownBy(() -> new JwtTokenProvider(new JwtProperties("   ", 1000L, ISSUER)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    @DisplayName("fails fast when the secret is too short for HS256")
    void weakSecretFailsAtStartup() {
        String tooShort = Base64.getEncoder().encodeToString("short".getBytes());

        assertThatThrownBy(() -> new JwtTokenProvider(new JwtProperties(tooShort, 1000L, ISSUER)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("256 bits");
    }

    @Test
    @DisplayName("fails fast when the secret is not valid base64")
    void nonBase64SecretFailsAtStartup() {
        assertThatThrownBy(() -> new JwtTokenProvider(
                new JwtProperties("not base64 !!! @@@", 1000L, ISSUER)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("base64");
    }

    /**
     * A base64url secret contains '-' and '_' where standard base64 has
     * '+' and '/'. Several key generators emit it, and the decoded bytes
     * are identical, so rejecting it was an arbitrary obstacle: it cost a
     * real startup failure with "Illegal base64 character: '_'".
     */
    @Test
    @DisplayName("accepts a base64url-encoded secret")
    void acceptsBase64UrlSecret() {
        byte[] raw = new byte[64];
        for (int i = 0; i < raw.length; i++) {
            // Values chosen so the standard encoding definitely contains
            // '+' and '/', which become '-' and '_' when URL-encoded.
            raw[i] = (byte) (i * 7 + 251);
        }
        String urlSafe = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        assertThat(urlSafe).containsAnyOf("-", "_");

        JwtTokenProvider urlProvider =
                new JwtTokenProvider(new JwtProperties(urlSafe, 3_600_000L, ISSUER));

        String token = urlProvider.generateToken(salesPrincipal);
        assertThat(urlProvider.extractEmail(token)).isEqualTo("ravi@salespro.com");
    }

    @Test
    @DisplayName("a base64url secret yields the same key as its standard-base64 form")
    void bothEncodingsProduceTheSameKey() {
        byte[] raw = new byte[64];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = (byte) (i * 7 + 251);
        }
        String standard = Base64.getEncoder().encodeToString(raw);
        String urlSafe = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        JwtTokenProvider a = new JwtTokenProvider(new JwtProperties(standard, 3_600_000L, ISSUER));
        JwtTokenProvider b = new JwtTokenProvider(new JwtProperties(urlSafe, 3_600_000L, ISSUER));

        // Same bytes, so a token minted by one must verify under the other.
        String token = a.generateToken(salesPrincipal);
        assertThat(b.parse(token)).isNotNull();
    }

    @Test
    @DisplayName("surrounding whitespace in the secret is tolerated")
    void trimsWhitespace() {
        JwtTokenProvider padded =
                new JwtTokenProvider(new JwtProperties("  " + SECRET + "\n", 3_600_000L, ISSUER));

        // A value pasted into an IDE run-configuration box easily picks up
        // a stray space or newline.
        assertThat(padded.parse(padded.generateToken(salesPrincipal))).isNotNull();
    }

    @Test
    @DisplayName("the too-short message states the actual size, so the fix is obvious")
    void weakSecretMessageIsSpecific() {
        String sixteenBytes = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new JwtTokenProvider(new JwtProperties(sixteenBytes, 1000L, ISSUER)))
                .hasMessageContaining("16 bytes")
                .hasMessageContaining("128 bits");
    }

    @Test
    @DisplayName("reports the configured expiry so clients can show a countdown")
    void exposesExpiry() {
        assertThat(provider.getExpirationMs()).isEqualTo(3_600_000L);
    }
}
