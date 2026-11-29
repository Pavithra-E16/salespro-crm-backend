package com.salespro.crm.security;

import com.salespro.crm.enums.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Gives the service layer access to the caller without every method
 * having to accept the principal as a parameter.
 *
 * This is what makes row-level security possible: a SALES user may only
 * see the leads assigned to them, while an ADMIN sees everything.
 */
@Component
public class CurrentUserProvider {

    /** The authenticated caller. */
    public CrmUserPrincipal require() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CrmUserPrincipal principal)) {
            // Unreachable through the API: every endpoint except login
            // requires authentication. Guards against misuse elsewhere.
            throw new AccessDeniedException("No authenticated user on this request");
        }
        return principal;
    }

    public Long requireId() {
        return require().getId();
    }

    public boolean isAdmin() {
        return require().getRole() == Role.ADMIN;
    }
}
