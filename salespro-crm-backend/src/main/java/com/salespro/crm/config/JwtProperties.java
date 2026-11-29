package com.salespro.crm.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe view of the app.jwt.* settings in application.properties.
 *
 * Binding them into a record means a missing or malformed value fails
 * at startup with a clear message, rather than at the first login
 * attempt.
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String secret,
        long expirationMs,
        String issuer
) {
}
