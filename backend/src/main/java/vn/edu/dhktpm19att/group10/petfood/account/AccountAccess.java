package vn.edu.dhktpm19att.group10.petfood.account;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/**
 * Re-checks the account in the database on every request, so a lock or role change takes effect at once even
 * though the Session still holds the old authorities. Shared by every module's service layer.
 */
@Service
public class AccountAccess {
    private final AccountRepository accounts;

    AccountAccess(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public static long actor(Authentication auth) {
        return Long.parseLong(auth.getName());
    }

    /** Returns the admin's id, or rejects with 403 ADMIN_REQUIRED. */
    public long requireActiveAdmin(Authentication auth) {
        long actor = actor(auth);
        if (!accounts.isActiveAdmin(actor)) {
            throw new ApiException(403, "ADMIN_REQUIRED", "Yêu cầu tài khoản quản trị đang hoạt động.");
        }
        return actor;
    }

    /** Returns the buyer's id, or rejects with 403 ACCOUNT_LOCKED and the caller's wording. */
    public long requireActiveBuyer(Authentication auth, String message) {
        long actor = actor(auth);
        if (!accounts.isActiveBuyer(actor)) throw new ApiException(403, "ACCOUNT_LOCKED", message);
        return actor;
    }

    /** Same as {@link #requireActiveBuyer} but also locks the account row until the transaction ends. */
    public long lockActiveBuyer(Authentication auth, String message) {
        long actor = actor(auth);
        if (!accounts.lockActiveBuyer(actor)) throw new ApiException(403, "ACCOUNT_LOCKED", message);
        return actor;
    }
}
