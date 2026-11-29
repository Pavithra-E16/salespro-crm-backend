package com.salespro.crm.security;

import com.salespro.crm.entity.User;
import com.salespro.crm.enums.Role;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * The authenticated user as Spring Security sees it.
 *
 * A custom principal (instead of Spring's built-in User) lets service
 * code read the database id and role of the caller directly, which the
 * later modules need in order to scope leads and opportunities to the
 * assigned sales employee.
 *
 * Note the authority is stored as "ROLE_ADMIN" / "ROLE_SALES": Spring
 * Security's hasRole('ADMIN') check prepends the ROLE_ prefix itself.
 */
public class CrmUserPrincipal implements UserDetails {

    private final Long id;
    private final String email;
    private final String fullName;
    private final String password;
    private final Role role;
    private final boolean active;

    public CrmUserPrincipal(User user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.fullName = user.getFullName();
        this.password = user.getPassword();
        this.role = user.getRole();
        // A null active column is treated as enabled, matching the
        // database default of 1.
        this.active = user.getActive() == null || user.getActive();
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public String getEmail() {
        return email;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    /** Login uses email, so email is the Spring Security username. */
    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    /** Deactivated users cannot log in or use an existing token. */
    @Override
    public boolean isEnabled() {
        return active;
    }
}
