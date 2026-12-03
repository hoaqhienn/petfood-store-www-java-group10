package vn.edu.dhktpm19att.group10.petfood.account;

import java.util.Locale;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.AccountDtos.AccountResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/** Sign-up and sign-in rules (BR05–BR06). The HTTP Session itself is handled by the controller. */
@Service
class AccountService {
    private final AccountRepository accounts;
    private final NotificationRepository notifications;
    private final PasswordEncoder passwords;
    private final String dummyHash;

    AccountService(AccountRepository accounts, NotificationRepository notifications, PasswordEncoder passwords) {
        this.accounts = accounts;
        this.notifications = notifications;
        this.passwords = passwords;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    /** Always a CUSTOMER; the welcome email is queued in the same transaction (BR19). */
    @Transactional
    public AccountResponse register(String email, String displayName, String password) {
        var account = accounts.insertCustomer(normalize(email), displayName.strip(), passwords.encode(password))
                .orElseThrow(() -> new ApiException(409, "EMAIL_EXISTS", "Email này đã được đăng ký."));
        notifications.enqueueRegistration(account.id());
        return AccountResponse.from(account);
    }

    /**
     * Checks the password even for an unknown email, so both cases take the same time and return the same
     * error; a locked account is reported only after the password matched.
     */
    public AccountResponse authenticate(String email, String password) {
        var account = accounts.byEmail(normalize(email)).orElse(null);
        boolean matches = passwords.matches(password, account == null ? dummyHash : account.passwordHash());
        if (account == null || !matches) {
            throw new ApiException(401, "INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng.");
        }
        if (!"ACTIVE".equals(account.status())) throw locked();
        return AccountResponse.from(account);
    }

    public AccountResponse current(Authentication auth) {
        return accounts.byId(AccountAccess.actor(auth)).filter(account -> "ACTIVE".equals(account.status()))
                .map(AccountResponse::from).orElseThrow(AccountService::locked);
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static ApiException locked() {
        return new ApiException(403, "ACCOUNT_LOCKED", "Tài khoản đã bị khóa.");
    }
}
