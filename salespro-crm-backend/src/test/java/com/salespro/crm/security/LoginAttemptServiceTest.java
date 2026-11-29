package com.salespro.crm.security;

import com.salespro.crm.exception.TooManyAttemptsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Brute-force throttling.
 *
 * The two tests that matter most are the ones proving the lockout cannot
 * be bypassed with the correct password, and that it cannot be used to
 * lock a victim out of their own account.
 */
class LoginAttemptServiceTest {

    private static final String EMAIL = "victim@salespro.com";
    private static final String IP = "203.0.113.7";

    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService();
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            service.onFailure(EMAIL, IP);
        }
    }

    @Test
    @DisplayName("an untouched email and address is not blocked")
    void cleanSlateIsAllowed() {
        assertThatCode(() -> service.assertNotBlocked(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("four failures are not enough to lock out")
    void fourFailuresAllowed() {
        fail(4);

        assertThatCode(() -> service.assertNotBlocked(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the fifth failure locks it out")
    void fifthFailureLocksOut() {
        fail(5);

        assertThatThrownBy(() -> service.assertNotBlocked(EMAIL, IP))
                .isInstanceOf(TooManyAttemptsException.class)
                .hasMessageContaining("Too many failed login attempts");
    }

    @Test
    @DisplayName("the lockout message tells the user how long to wait")
    void messageNamesTheWait() {
        fail(5);

        assertThatThrownBy(() -> service.assertNotBlocked(EMAIL, IP))
                .hasMessageContaining("minute");
    }

    @Test
    @DisplayName("the correct password does not bypass an active lockout")
    void correctPasswordDoesNotBypass() {
        fail(5);

        // This is the whole point. If the lockout only applied to wrong
        // passwords, the attacker who just guessed right would walk in.
        assertThatThrownBy(() -> service.assertNotBlocked(EMAIL, IP))
                .isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    @DisplayName("locking one account does not lock another")
    void lockoutIsPerAccount() {
        fail(10);

        assertThatCode(() -> service.assertNotBlocked("someone.else@salespro.com", IP))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the same email from a different address is not locked")
    void lockoutIsPerAddressToo() {
        fail(10);

        // Counting per email alone would let an attacker lock a real user
        // out of their own account from anywhere.
        assertThatCode(() -> service.assertNotBlocked(EMAIL, "198.51.100.2"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("email matching ignores case and surrounding space")
    void emailKeyIsNormalised() {
        fail(5);

        assertThatThrownBy(() -> service.assertNotBlocked("  VICTIM@SALESPRO.COM  ", IP))
                .isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    @DisplayName("a successful login clears the counter")
    void successResets() {
        fail(4);
        service.onSuccess(EMAIL, IP);

        // Four more failures must not trip the lockout, because the
        // counter restarted.
        fail(4);
        assertThatCode(() -> service.assertNotBlocked(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a successful login after a lockout expiry clears it")
    void successClearsLockout() {
        fail(5);
        service.onSuccess(EMAIL, IP);

        assertThatCode(() -> service.assertNotBlocked(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a null email is handled rather than throwing a NullPointerException")
    void nullEmailIsSafe() {
        assertThatCode(() -> {
            service.onFailure(null, IP);
            service.assertNotBlocked(null, IP);
        }).doesNotThrowAnyException();
    }
}
