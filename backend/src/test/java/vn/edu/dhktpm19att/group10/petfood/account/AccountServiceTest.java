package vn.edu.dhktpm19att.group10.petfood.account;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.edu.dhktpm19att.group10.petfood.account.AccountRepository.Account;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests of sign-up and sign-in rules, with the repositories mocked. */
class AccountServiceTest {
    /** Readable stand-in for PBKDF2: the "hash" is the password with a prefix. */
    private static final PasswordEncoder PASSWORDS = new PasswordEncoder() {
        @Override
        public String encode(CharSequence raw) {
            return "hashed:" + raw;
        }

        @Override
        public boolean matches(CharSequence raw, String encoded) {
            return encode(raw).equals(encoded);
        }
    };

    AccountRepository accounts = mock(AccountRepository.class);
    NotificationRepository notifications = mock(NotificationRepository.class);
    AccountService service;

    @BeforeEach
    void setUp() {
        service = new AccountService(accounts, notifications, PASSWORDS);
    }

    private static Account account(long id, String status) {
        return new Account(id, "an@example.test", "An", null, "CUSTOMER", status, 0, "hashed:matkhau123");
    }

    @Test
    void registerNormalizesEmailHashesPasswordAndQueuesWelcomeMail() {
        when(accounts.insertCustomer("an@example.test", "An", "hashed:matkhau123"))
                .thenReturn(Optional.of(account(7, "ACTIVE")));

        var created = service.register("  An@Example.TEST ", "  An ", "matkhau123");

        assertThat(created.id()).isEqualTo("7");
        assertThat(created.role()).isEqualTo("CUSTOMER");
        verify(notifications).enqueueRegistration(7);
    }

    @Test
    void registerWithTakenEmailIsRejectedWithoutMail() {
        when(accounts.insertCustomer("an@example.test", "An", "hashed:matkhau123")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.register("an@example.test", "An", "matkhau123"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(409);
                    assertThat(e.code()).isEqualTo("EMAIL_EXISTS");
                });
        verify(notifications, never()).enqueueRegistration(anyLong());
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameError() {
        when(accounts.byEmail("an@example.test")).thenReturn(Optional.of(account(7, "ACTIVE")));
        when(accounts.byEmail("ai@example.test")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.authenticate("an@example.test", "sai-mat-khau"))
                .hasMessage("Email hoặc mật khẩu không đúng.");
        assertThatThrownBy(() -> service.authenticate("ai@example.test", "matkhau123"))
                .hasMessage("Email hoặc mật khẩu không đúng.");
    }

    @Test
    void lockedAccountIsReportedOnlyAfterThePasswordMatched() {
        when(accounts.byEmail("an@example.test")).thenReturn(Optional.of(account(7, "LOCKED")));

        assertThatThrownBy(() -> service.authenticate("an@example.test", "sai-mat-khau"))
                .extracting("code").isEqualTo("INVALID_CREDENTIALS");
        assertThatThrownBy(() -> service.authenticate("AN@example.test", "matkhau123"))
                .extracting("code").isEqualTo("ACCOUNT_LOCKED");
    }

    @Test
    void currentAccountMustStillBeActive() {
        var auth = new TestingAuthenticationToken("7", null, "ROLE_CUSTOMER");
        when(accounts.byId(7)).thenReturn(Optional.of(account(7, "ACTIVE")));
        assertThat(service.current(auth).email()).isEqualTo("an@example.test");

        when(accounts.byId(7)).thenReturn(Optional.of(account(7, "LOCKED")));
        assertThatThrownBy(() -> service.current(auth)).extracting("status").isEqualTo(403);
    }
}
