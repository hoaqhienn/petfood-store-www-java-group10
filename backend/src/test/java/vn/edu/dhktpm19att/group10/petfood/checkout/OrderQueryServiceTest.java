package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.AdminFilter;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests of order reads: a customer only sees their own orders (BR15), bad ids and filters are rejected. */
class OrderQueryServiceTest {
    private static final UUID ORDER = UUID.fromString("7f0c3c52-62a1-4d4b-9a1e-0d7f6a3b2c11");
    private static final long CUSTOMER = 7;

    AccountAccess access = mock(AccountAccess.class);
    OrderRepository orders = mock(OrderRepository.class);
    OrderQueryService service = new OrderQueryService(access, orders);
    Authentication customer = new TestingAuthenticationToken("7", null, "ROLE_CUSTOMER");
    Authentication admin = new TestingAuthenticationToken("1", null, "ROLE_ADMIN");

    @BeforeEach
    void setUp() {
        when(access.requireActiveBuyer(eq(customer), anyString())).thenReturn(CUSTOMER);
        when(access.requireActiveAdmin(admin)).thenReturn(1L);
    }

    private static void assertRejected(Runnable call, int status, String code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(status);
            assertThat(e.code()).isEqualTo(code);
        });
    }

    @Test
    void anotherCustomersOrderLooksExactlyLikeAMissingOne() {
        // The query is scoped to the caller, so someone else's order is simply not found.
        when(orders.findDetail(ORDER, CUSTOMER)).thenReturn(Optional.empty());
        assertRejected(() -> service.customerOrder(customer, ORDER.toString()), 404, "ORDER_NOT_FOUND");
        verify(orders).findDetail(ORDER, CUSTOMER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "123", "7f0c3c52-62a1-4d4b-9a1e", "7f0c3c52-62a1-4d4b-9a1e-0d7f6a3b2c1z",
            "../../admin", ""})
    void malformedOrderIdsAreNotFoundWithoutAQuery(String id) {
        assertRejected(() -> service.customerOrder(customer, id), 404, "ORDER_NOT_FOUND");
        assertRejected(() -> service.adminOrder(admin, id), 404, "ORDER_NOT_FOUND");
        verify(orders, never()).findDetail(any(), any());
    }

    @Test
    void lockedCustomerCannotReadOrders() {
        Authentication locked = new TestingAuthenticationToken("8", null, "ROLE_CUSTOMER");
        when(access.requireActiveBuyer(eq(locked), anyString()))
                .thenThrow(new ApiException(403, "ACCOUNT_LOCKED", "Tài khoản không thể xem đơn hàng."));
        assertRejected(() -> service.customerOrders(locked, 0, 10), 403, "ACCOUNT_LOCKED");
        assertRejected(() -> service.customerOrder(locked, ORDER.toString()), 403, "ACCOUNT_LOCKED");
        verifyNoInteractions(orders);
    }

    @Test
    void nonAdminCannotSearchOrReadAnyOrder() {
        when(access.requireActiveAdmin(customer))
                .thenThrow(new ApiException(403, "ADMIN_REQUIRED", "Yêu cầu tài khoản quản trị đang hoạt động."));
        AdminFilter none = new AdminFilter(null, null, null, null, null);
        assertRejected(() -> service.adminOrders(customer, none, 0, 10), 403, "ADMIN_REQUIRED");
        assertRejected(() -> service.adminOrder(customer, ORDER.toString()), 403, "ADMIN_REQUIRED");
        verifyNoInteractions(orders);
    }

    @Test
    void invalidAdminFiltersAreRejected() {
        AdminFilter none = new AdminFilter(null, null, null, null, null);
        assertRejected(() -> service.adminOrders(admin, none, -1, 10), 400, "INVALID_QUERY");
        assertRejected(() -> service.adminOrders(admin, none, 0, 0), 400, "INVALID_QUERY");
        assertRejected(() -> service.adminOrders(admin, none, 0, 101), 400, "INVALID_QUERY");
        assertRejected(() -> service.adminOrders(admin, new AdminFilter(null, null, "LOST", null, null), 0, 10),
                400, "INVALID_QUERY");
        assertRejected(() -> service.adminOrders(admin, new AdminFilter("x".repeat(101), null, null, null, null), 0, 10),
                400, "INVALID_QUERY");
        assertRejected(() -> service.adminOrders(admin, new AdminFilter(null, "x".repeat(255), null, null, null), 0, 10),
                400, "INVALID_QUERY");
        assertRejected(() -> service.adminOrders(admin, new AdminFilter(null, null, null,
                LocalDate.of(2026, 11, 13), LocalDate.of(2026, 11, 12)), 0, 10), 400, "INVALID_QUERY");
        verify(orders, never()).search(any(), anyInt(), anyInt());
    }

    @Test
    void blankStatusFromAFormMeansNoFilter() {
        service.adminOrders(admin, new AdminFilter(null, null, " ", null, null), 0, 10);
        verify(orders).search(new AdminFilter(null, null, null, null, null), 0, 10);
        verify(orders, never()).countByCustomer(anyLong());
    }
}
