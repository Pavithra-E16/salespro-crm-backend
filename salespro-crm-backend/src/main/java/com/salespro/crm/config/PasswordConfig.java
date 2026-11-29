package com.salespro.crm.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Provides the password hasher.
 *
 * Declared in Phase 4 (before Spring Security is wired up in Phase 5)
 * so that no user is ever stored with a plain-text password.
 * BCrypt automatically generates and embeds a random salt in each hash.
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
