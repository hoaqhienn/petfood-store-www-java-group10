package vn.edu.dhktpm19att.group10.petfood.account;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests of the admin user rules (BR08, AC33), with access checks and repositories mocked. */
class AdminUserServiceTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long ADMIN = 1;

    AccountAccess access = mock(AccountAccess.class);
    UserAccountRepository users = mock(UserAccountRepository.class);
    NotificationRepository notifications = mock(NotificationRepository.class);
    AdminUserService service = new AdminUserService(access, users, notifications);
    Authentication auth = new TestingAuthenticationToken("1", null, "ROLE_ADMIN");

    @BeforeEach
    void signedInAsAdmin() {
        when(access.requireActiveAdmin(auth)).thenReturn(ADMIN);
    }

    private static UserAccount user(long id, String role, String status, long version) {
        var user = mock(UserAccount.class);
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        when(user.getStatus()).thenReturn(status);
        when(user.getVersion()).thenReturn(version);
        when(user.getDisplayName()).thenReturn("Tên");
        return user;
    }

    private static void assertRejected(Runnable call, int status, String code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(status);
            assertThat(e.code()).isEqualTo(code);
        });
    }

    @Test
    void roleEmailAndPasswordCannotBeMassAssigned() {
        for (String field : List.of("role", "email", "password", "id")) {
            assertRejected(() -> service.update(auth, "5", JSON.createObjectNode().put(field, "x").put("version", 0)),
                    422, "INVALID_INPUT");
        }
        verify(users, never()).lockById(anyLong());
    }

    @Test
    void lockingACustomerUpdatesTheProfile() {
        var customer = user(5, "CUSTOMER", "ACTIVE", 2);
        when(users.lockById(5)).thenReturn(Optional.of(customer));

        service.update(auth, "5", JSON.createObjectNode().put("status", "LOCKED").put("version", 2));

        verify(customer).updateProfile("Tên", null, "LOCKED");
        verify(users).flush();
    }

    @Test
    void staleVersionIsAConflict() {
        var customer = user(5, "CUSTOMER", "ACTIVE", 3);
        when(users.lockById(5)).thenReturn(Optional.of(customer));

        assertRejected(() -> service.update(auth, "5", JSON.createObjectNode().put("status", "LOCKED").put("version", 2)),
                409, "VERSION_CONFLICT");
    }

    @Test
    void anAdminCannotLockOrDeleteThemselves() {
        var self = user(ADMIN, "ADMIN", "ACTIVE", 0);
        when(users.lockById(ADMIN)).thenReturn(Optional.of(self));

        assertRejected(() -> service.update(auth, "1", JSON.createObjectNode().put("status", "LOCKED").put("version", 0)),
                409, "ADMIN_PROTECTED");
        assertRejected(() -> service.delete(auth, "1"), 409, "ADMIN_PROTECTED");
        verify(users, never()).delete(any(UserAccount.class));
    }

    @Test
    void theLastOtherActiveAdminCannotBeLocked() {
        var other = user(2, "ADMIN", "ACTIVE", 0);
        when(users.lockById(2)).thenReturn(Optional.of(other));
        when(users.lockActiveAdmins()).thenReturn(List.of(other));

        assertRejected(() -> service.update(auth, "2", JSON.createObjectNode().put("status", "LOCKED").put("version", 0)),
                409, "ADMIN_PROTECTED");

        var me = user(ADMIN, "ADMIN", "ACTIVE", 0);
        when(users.lockActiveAdmins()).thenReturn(List.of(me, other));
        service.update(auth, "2", JSON.createObjectNode().put("status", "LOCKED").put("version", 0));
        verify(other).updateProfile(anyString(), any(), anyString());
    }

    @Test
    void anAccountWithOrdersCanOnlyBeLocked() {
        var customer = user(5, "CUSTOMER", "ACTIVE", 0);
        when(users.lockById(5)).thenReturn(Optional.of(customer));
        when(users.countOrders(5)).thenReturn(1L);

        assertRejected(() -> service.delete(auth, "5"), 409, "USER_HAS_ORDERS");
        verify(users, never()).delete(any(UserAccount.class));

        when(users.countOrders(5)).thenReturn(0L);
        service.delete(auth, "5");
        verify(notifications).cancelPendingFor(5);
        verify(users).delete(customer);
    }

    @Test
    void unknownOrMalformedIdIsNotFound() {
        when(users.lockById(9)).thenReturn(Optional.empty());

        assertRejected(() -> service.delete(auth, "9"), 404, "USER_NOT_FOUND");
        assertRejected(() -> service.detail(auth, "-1"), 404, "USER_NOT_FOUND");
    }
}
