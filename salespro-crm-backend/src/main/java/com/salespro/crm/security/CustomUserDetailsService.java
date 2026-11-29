package com.salespro.crm.security;

import com.salespro.crm.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads a user from the database for Spring Security.
 *
 * Used twice:
 *  - at login, by the authentication manager, to fetch the stored hash
 *  - on every authenticated request, by {@link JwtAuthenticationFilter},
 *    so that a user deactivated a minute ago cannot keep using a token
 *    that has not expired yet.
 */
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmailIgnoreCase(email)
                .map(CrmUserPrincipal::new)
                // Deliberately vague: revealing whether an email exists
                // would let an attacker enumerate accounts.
                .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password"));
    }
}
