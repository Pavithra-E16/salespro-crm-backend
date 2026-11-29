package com.salespro.crm.service;

import com.salespro.crm.dto.request.CreateUserRequest;
import com.salespro.crm.dto.request.UpdateUserRequest;
import com.salespro.crm.dto.response.UserResponse;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.Role;
import com.salespro.crm.exception.DuplicateResourceException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceImplTest {

    private static final long USER_ID = 5L;

    @Mock private UserRepository userRepository;

    /** A real encoder, so the hashing assertions mean something. */
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private UserServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserServiceImpl(userRepository, passwordEncoder);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateUserRequest create(String email, String password, Role role, Boolean active) {
        return new CreateUserRequest("Priya Nair", email, password, role, active);
    }

    private User existing() {
        return User.builder()
                .id(USER_ID).fullName("Priya Nair").email("priya@salespro.com")
                .password(passwordEncoder.encode("Original@123"))
                .role(Role.SALES).active(true).build();
    }

    // ----------------------------------------------------------------

    @Test
    @DisplayName("hashes the password with BCrypt before saving, and never stores it plainly")
    void hashesPassword() {
        service.createUser(create("priya@salespro.com", "Secret@12345", Role.SALES, null));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        String stored = captor.getValue().getPassword();

        assertThat(stored).isNotEqualTo("Secret@12345");
        assertThat(stored).startsWith("$2a$").hasSize(60);
        assertThat(passwordEncoder.matches("Secret@12345", stored)).isTrue();
    }

    @Test
    @DisplayName("never exposes the password hash in the response")
    void responseHasNoPassword() {
        UserResponse response =
                service.createUser(create("priya@salespro.com", "Secret@12345", Role.SALES, null));

        // UserResponse is a record with no password component, so this is
        // structurally guaranteed; the assertion documents the intent.
        assertThat(response.toString()).doesNotContain("Secret@12345");
        assertThat(response.toString()).doesNotContain("$2a$");
    }

    @Test
    @DisplayName("stores the email lowercased and trimmed")
    void normalisesEmail() {
        UserResponse response =
                service.createUser(create("  PRIYA@SalesPro.COM  ", "Secret@12345", Role.ADMIN, null));

        assertThat(response.email()).isEqualTo("priya@salespro.com");
    }

    @Test
    @DisplayName("defaults a new account to active")
    void defaultsToActive() {
        assertThat(service.createUser(create("p@x.com", "Secret@12345", Role.SALES, null)).active())
                .isTrue();
    }

    @Test
    @DisplayName("honours active=false on creation")
    void honoursInactive() {
        assertThat(service.createUser(create("p@x.com", "Secret@12345", Role.SALES, false)).active())
                .isFalse();
    }

    @Test
    @DisplayName("refuses a duplicate email case-insensitively")
    void refusesDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("priya@salespro.com")).thenReturn(true);

        assertThatThrownBy(() ->
                service.createUser(create("PRIYA@SALESPRO.COM", "Secret@12345", Role.SALES, null)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already exists with email");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("keeps the existing password when the update omits one")
    void updateWithoutPasswordKeepsIt() {
        User user = existing();
        String before = user.getPassword();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        service.updateUser(USER_ID, new UpdateUserRequest(
                "Priya Nair", "priya@salespro.com", Role.SALES, null));

        assertThat(user.getPassword()).isEqualTo(before);
    }

    @Test
    @DisplayName("treats a blank password on update as 'leave it alone'")
    void blankPasswordKeepsIt() {
        User user = existing();
        String before = user.getPassword();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        service.updateUser(USER_ID, new UpdateUserRequest(
                "Priya Nair", "priya@salespro.com", Role.SALES, "   "));

        assertThat(user.getPassword()).isEqualTo(before);
    }

    @Test
    @DisplayName("re-hashes when the update supplies a new password")
    void updateWithPasswordReHashes() {
        User user = existing();
        String before = user.getPassword();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        service.updateUser(USER_ID, new UpdateUserRequest(
                "Priya Nair", "priya@salespro.com", Role.SALES, "BrandNew@12345"));

        assertThat(user.getPassword()).isNotEqualTo(before);
        assertThat(passwordEncoder.matches("BrandNew@12345", user.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("Original@123", user.getPassword())).isFalse();
    }

    @Test
    @DisplayName("lets a user keep their own email on update")
    void keepsOwnEmail() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(existing()));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("priya@salespro.com", USER_ID))
                .thenReturn(false);

        assertThat(service.updateUser(USER_ID, new UpdateUserRequest(
                "Priya N", "priya@salespro.com", Role.ADMIN, null)).role())
                .isEqualTo(Role.ADMIN);
    }

    @Test
    @DisplayName("refuses taking another user's email")
    void refusesStealingEmail() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(existing()));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("taken@salespro.com", USER_ID))
                .thenReturn(true);

        assertThatThrownBy(() -> service.updateUser(USER_ID, new UpdateUserRequest(
                "Priya", "taken@salespro.com", Role.SALES, null)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("Another user");
    }

    @Test
    @DisplayName("deactivates and reactivates")
    void togglesStatus() {
        User user = existing();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        assertThat(service.updateStatus(USER_ID, false).active()).isFalse();
        assertThat(service.updateStatus(USER_ID, true).active()).isTrue();
    }

    @Test
    @DisplayName("404 for a user that does not exist")
    void missingUser() {
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getUserById(404L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("User not found with id 404");
    }

    @Test
    @DisplayName("a blank search is passed through as no filter")
    void blankSearchIsNoFilter() {
        when(userRepository.search(isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.getUsers("   ", null, null, PageRequest.of(0, 20));

        verify(userRepository).search(isNull(), isNull(), isNull(), any(Pageable.class));
    }
}
