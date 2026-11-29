package com.salespro.crm.security;

import com.salespro.crm.enums.Role;
import com.salespro.crm.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Used only when app.security.enabled=false (local testing with Postman).
 *
 * A request that carries no token runs as the first active ADMIN user in
 * the database, so the services' "current user" logic and the ADMIN-only
 * endpoints keep working without logging in. A request that does carry a
 * valid token is still treated as that user.
 *
 * Not a @Component on purpose: Spring Boot would otherwise register it as
 * a servlet filter for every request, even with security enabled.
 */
@RequiredArgsConstructor
public class DevAutoLoginFilter extends OncePerRequestFilter {

    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            userRepository.findFirstByRoleAndActiveTrueOrderByIdAsc(Role.ADMIN)
                    .map(CrmUserPrincipal::new)
                    .ifPresent(principal -> SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(
                                    principal, null, principal.getAuthorities())));
        }
        chain.doFilter(request, response);
    }
}
