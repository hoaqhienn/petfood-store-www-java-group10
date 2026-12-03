package vn.edu.dhktpm19att.group10.petfood.account;

import java.time.Instant;

import vn.edu.dhktpm19att.group10.petfood.account.AccountRepository.Account;
import vn.edu.dhktpm19att.group10.petfood.account.NotificationRepository.Notification;

/** Response bodies of the account module. Repository rows never leave the service layer. */
final class AccountDtos {
    private AccountDtos() {}

    /** The signed-in account. Never carries the password hash. */
    record AccountResponse(String id, String email, String displayName, String phone, String role, String status,
            long version) {
        static AccountResponse from(Account account) {
            return new AccountResponse(Long.toString(account.id()), account.email(), account.displayName(),
                    account.phone(), account.role(), account.status(), account.version());
        }
    }

    /** The admin view of an account, with how many orders it has. */
    record UserResponse(String id, String email, String displayName, String phone, String role, String status,
            Instant createdAt, long version, long orderCount) {
        static UserResponse from(UserAccount user, long orderCount) {
            return new UserResponse(user.getId().toString(), user.getEmail(), user.getDisplayName(), user.getPhone(),
                    user.getRole(), user.getStatus(), user.getCreatedAt(), user.getVersion(), orderCount);
        }
    }

    /** An outbox email; the recipient is masked. */
    record NotificationResponse(String id, String type, String status, int attempts, Instant nextAttemptAt,
            Instant createdAt, Instant sentAt, String orderCode, String recipient) {
        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.id(), n.type(), n.status(), n.attempts(), n.nextAttemptAt(),
                    n.createdAt(), n.sentAt(), n.orderCode(), NotificationService.mask(n.recipient()));
        }
    }
}
