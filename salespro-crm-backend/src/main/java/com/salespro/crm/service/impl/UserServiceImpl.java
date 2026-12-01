package com.salespro.crm.service.impl;

import com.salespro.crm.dto.request.CreateUserRequest;
import com.salespro.crm.dto.request.UpdateUserRequest;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.dto.response.UserResponse;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.Role;
import com.salespro.crm.exception.DuplicateResourceException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.service.UserService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = normalizeEmail(request.email());

        // Checked here so the client gets a clear 409 with a useful message
        // instead of a raw unique-index violation from the database.
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("A user already exists with email " + email);
        }

        User user = User.builder()
                .fullName(request.fullName().trim())
                .email(email)
                // Hash before persisting. The plain password is never stored.
                .password(passwordEncoder.encode(request.password()))
                .role(request.role())
                .active(request.active() == null || request.active())
                .build();

        User saved = userRepository.save(user);
        // Email is personal data and ends up in log aggregators, so only
        // the id and role are recorded. The id is enough to look the user
        // up when investigating.
        log.info("Created user id={} role={}", saved.getId(), saved.getRole());
        return UserResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> getUsers(String search, Role role, Boolean active, Pageable pageable) {
        // Blank search means no filter, so an empty ?search= behaves like omitting it.
        String term = StringUtils.hasText(search) ? search.trim() : null;
        return PageResponse.from(
                userRepository.search(term, role, active, pageable),
                UserResponse::from
        );
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        return UserResponse.from(findOrThrow(id));
    }

    @Override
    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findOrThrow(id);
        String email = normalizeEmail(request.email());

        // Keeping the same email is fine, but taking another user email is not.
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new DuplicateResourceException("Another user already uses email " + email);
        }

        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setRole(request.role());

        // Password is optional on update: only re-hash when one was sent.
        if (StringUtils.hasText(request.password())) {
            user.setPassword(passwordEncoder.encode(request.password()));
            log.info("Password reset for user id={}", id);
        }

        log.info("Updated user id={}", id);
        return UserResponse.from(user);
    }

    @Override
    @Transactional
    public UserResponse updateStatus(Long id, Boolean active) {
        User user = findOrThrow(id);
        user.setActive(active);
        log.info("Set user id={} active={}", id, active);
        return UserResponse.from(user);
    }

    private User findOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    /** Emails are stored lowercase so lookups and uniqueness are predictable. */
    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
