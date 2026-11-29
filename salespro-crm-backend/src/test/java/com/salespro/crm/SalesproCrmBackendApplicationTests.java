package com.salespro.crm;

import com.salespro.crm.controller.ActivityController;
import com.salespro.crm.controller.AuthController;
import com.salespro.crm.controller.CustomerController;
import com.salespro.crm.controller.DashboardController;
import com.salespro.crm.controller.LeadController;
import com.salespro.crm.controller.OpportunityController;
import com.salespro.crm.controller.UserController;
import com.salespro.crm.security.JwtAuthenticationFilter;
import com.salespro.crm.security.JwtTokenProvider;
import com.salespro.crm.security.LoginAttemptService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the whole Spring context starts and is wired as intended.
 *
 * This catches the class of mistake unit tests cannot: a missing bean, a
 * circular dependency, a property that fails to bind, two beans of the
 * same type with no qualifier. It runs without a database (see
 * application-test.properties), so it works in CI.
 */
@SpringBootTest
@ActiveProfiles("test")
class SalesproCrmBackendApplicationTests {

    @Autowired
    private LeadController leadController;
    @Autowired
    private CustomerController customerController;
    @Autowired
    private OpportunityController opportunityController;
    @Autowired
    private ActivityController activityController;
    @Autowired
    private DashboardController dashboardController;
    @Autowired
    private UserController userController;
    @Autowired
    private AuthController authController;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;
    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;
    @Autowired
    private LoginAttemptService loginAttemptService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void contextLoads() {
        assertThat(leadController).isNotNull();
        assertThat(customerController).isNotNull();
        assertThat(opportunityController).isNotNull();
        assertThat(activityController).isNotNull();
        assertThat(dashboardController).isNotNull();
        assertThat(userController).isNotNull();
        assertThat(authController).isNotNull();
    }

    @Test
    void securityBeansArePresent() {
        assertThat(jwtTokenProvider).isNotNull();
        assertThat(jwtAuthenticationFilter).isNotNull();
        assertThat(loginAttemptService).isNotNull();
    }

    /**
     * The spec requires BCrypt specifically, and a silent swap to a
     * weaker encoder would not break any other test: existing hashes
     * would simply stop matching at login.
     */
    @Test
    void passwordEncoderIsBCrypt() {
        assertThat(passwordEncoder).isInstanceOf(BCryptPasswordEncoder.class);

        String hash = passwordEncoder.encode("Admin@12345");
        assertThat(hash).startsWith("$2a$");
        assertThat(hash).hasSize(60);
        assertThat(passwordEncoder.matches("Admin@12345", hash)).isTrue();
        assertThat(passwordEncoder.matches("wrong", hash)).isFalse();
    }

    /**
     * BCrypt must salt each hash, so the same password encodes
     * differently every time. If this ever fails, the encoder has been
     * replaced with something unsalted and the password table becomes
     * vulnerable to a rainbow-table attack.
     */
    @Test
    void identicalPasswordsProduceDifferentHashes() {
        String first = passwordEncoder.encode("SamePassword@1");
        String second = passwordEncoder.encode("SamePassword@1");

        assertThat(first).isNotEqualTo(second);
        assertThat(passwordEncoder.matches("SamePassword@1", first)).isTrue();
        assertThat(passwordEncoder.matches("SamePassword@1", second)).isTrue();
    }

    @Test
    void jwtPropertiesBindFromConfiguration() {
        assertThat(jwtTokenProvider.getExpirationMs()).isEqualTo(3_600_000L);
    }
}
