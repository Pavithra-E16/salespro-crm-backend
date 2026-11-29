package com.salespro.crm.config;

import com.salespro.crm.security.CustomUserDetailsService;
import com.salespro.crm.security.JwtAccessDeniedHandler;
import com.salespro.crm.security.JwtAuthenticationEntryPoint;
import com.salespro.crm.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.security.DevAutoLoginFilter;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * The security rules for the whole API.
 *
 * {@code @EnableMethodSecurity} switches on {@code @PreAuthorize}, which
 * is how individual endpoints restrict themselves to ADMIN.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint authenticationEntryPoint;
    private final JwtAccessDeniedHandler accessDeniedHandler;
    private final CustomUserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    private final UserRepository userRepository;

    /**
     * false = no token needed (local testing with Postman). Every request
     * without a token runs as the first active ADMIN user. Defaults to
     * true so authentication is only off where a profile says so.
     */
    @Value("${app.security.enabled:true}")
    private boolean securityEnabled;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // Disabled because the API is stateless and authenticated by a
                // token in a header, not by a session cookie. With no cookie
                // there is nothing for a CSRF attack to ride on.
                .csrf(csrf -> csrf.disable())

                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                // Hardening headers. Spring Security already sends
                // X-Content-Type-Options and X-Frame-Options; these add the
                // rest that a JSON API should declare.
                .headers(headers -> headers
                        // This API only ever returns JSON, so nothing should
                        // be loaded or framed from a response. If a browser
                        // is ever tricked into rendering one as HTML, this
                        // stops any script in it from running.
                        .contentSecurityPolicy(csp ->
                                csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        // Keeps API URLs, which contain record ids, out of
                        // the Referer header sent to third-party sites.
                        .referrerPolicy(referrer ->
                                referrer.policy(ReferrerPolicy.NO_REFERRER))
                        // Only takes effect over HTTPS, which is where it
                        // matters: it stops a later downgrade to plain HTTP.
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31_536_000)))

                // No HTTP session is ever created: every request must carry its
                // own token. This is what makes the API horizontally scalable.
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))

                .authorizeHttpRequests(auth -> {
                    if (!securityEnabled) {
                        // Authentication switched off: no token needed.
                        auth.anyRequest().permitAll();
                        return;
                    }
                    auth
                            // Pre-flight requests carry no token by design.
                            .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                            // Logging in cannot itself require a token.
                            .requestMatchers("/api/auth/login").permitAll()
                            // Everything else needs a valid token.
                            .anyRequest().authenticated();
                })

                .authenticationProvider(daoAuthenticationProvider())

                // Our filter runs before the username/password filter so that
                // a request carrying a token is already authenticated by the
                // time the authorization rules above are evaluated.
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        if (!securityEnabled) {
            // Requests without a token run as an ADMIN user, so services
            // that need "the current user" still work.
            http.addFilterAfter(new DevAutoLoginFilter(userRepository), JwtAuthenticationFilter.class);
        }

        return http.build();
    }

    /**
     * How a login is verified: load the user by email through our
     * service, then compare the submitted password against the stored
     * BCrypt hash.
     *
     * Deliberately NOT a @Bean. Exposing an AuthenticationProvider as a
     * bean makes Spring Security skip its own UserDetailsService
     * auto-configuration and log a warning about it at startup. Building
     * it here and registering it on the filter chain keeps the behaviour
     * identical without the ambiguity.
     */
    private DaoAuthenticationProvider daoAuthenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        // An unknown email is reported as "bad credentials" rather than
        // "no such user", so the API cannot be used to discover which
        // email addresses have accounts.
        provider.setHideUserNotFoundExceptions(true);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }

    /**
     * Allows the React dev server to call this API from the browser.
     * Origins are listed explicitly because credentials are allowed, and
     * the CORS spec forbids combining a wildcard origin with credentials.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Request-Id"));
        // X-Request-Id must be exposed, or the browser hides it from the
        // React app and the frontend cannot show the user a trace id to
        // quote when reporting an error.
        config.setExposedHeaders(List.of("Authorization", "X-Request-Id"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
