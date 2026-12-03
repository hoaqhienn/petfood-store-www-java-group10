package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.node.IntNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.CancelRequest;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.QuantityChange;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.Transition;
import vn.edu.dhktpm19att.group10.petfood.checkout.OrderRepository.OrderState;
import vn.edu.dhktpm19att.group10.petfood.checkout.OrderRepository.OrderedItem;
import vn.edu.dhktpm19att.group10.petfood.checkout.OrderRepository.StockLine;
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
import static org.mockito.Mockito.when;

/** Unit tests of order changes: cancellation, status transitions (BR16) and quantity edits (BR17). */
class OrderCommandServiceTest {
    private static final UUID ORDER = UUID.fromString("7f0c3c52-62a1-4d4b-9a1e-0d7f6a3b2c11");
    private static final String ID = ORDER.toString();
    private static final long ADMIN = 1;
    private static final long CUSTOMER = 7;

    AccountAccess access = mock(AccountAccess.class);
    OrderRepository orders = mock(OrderRepository.class);
    OrderQueryService queries = mock(OrderQueryService.class);
    OrderCommandService service = new OrderCommandService(access, orders, queries);
    Authentication admin = new TestingAuthenticationToken("1", null, "ROLE_ADMIN");
    Authentication customer = new TestingAuthenticationToken("7", null, "ROLE_CUSTOMER");

    @BeforeEach
    void setUp() {
        when(access.requireActiveAdmin(admin)).thenReturn(ADMIN);
        when(access.lockActiveBuyer(eq(customer), anyString())).thenReturn(CUSTOMER);
        when(orders.stockLines(ORDER)).thenReturn(List.of(new StockLine(10, "SKU-10", 2)));
    }

    private void order(String status, long version) {
        when(orders.lockOrder(eq(ORDER), any())).thenReturn(Optional.of(new OrderState(status, version)));
    }

    private static void assertRejected(Runnable call, int status, String code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(status);
            assertThat(e.code()).isEqualTo(code);
        });
    }

    @Test
    void customerCancelsAPendingOrderAndStockReturns() {
        order("PENDING", 4);

        var result = service.cancelByCustomer(customer, ID, new CancelRequest(" Đổi ý ", 4L));

        assertThat(result.status()).isEqualTo("CANCELLED");
        assertThat(result.version()).isEqualTo(5);
        verify(orders).changeStock(10, 2);
        verify(orders).insertMovement(10, "SKU-10", ORDER, CUSTOMER, 2, "ORDER_CANCELLED");
        verify(orders).insertStatusHistory(ORDER, CUSTOMER, "ORDER_CANCELLED", null, "CANCELLED", "Đổi ý");
    }

    @Test
    void customerCannotCancelAfterConfirmationOrWithAStaleVersion() {
        order("CONFIRMED", 4);
        assertRejected(() -> service.cancelByCustomer(customer, ID, new CancelRequest("Đổi ý", 4L)),
                409, "INVALID_ORDER_TRANSITION");

        order("PENDING", 5);
        assertRejected(() -> service.cancelByCustomer(customer, ID, new CancelRequest("Đổi ý", 4L)),
                409, "VERSION_CONFLICT");
        verify(orders, never()).changeStock(anyLong(), anyInt());
    }

    @Test
    void onlyAllowedTransitionsAreAccepted() {
        order("PENDING", 0);
        assertRejected(() -> service.transition(admin, ID, new Transition("SHIPPING", null, 0L, null)),
                409, "INVALID_ORDER_TRANSITION");

        order("COMPLETED", 0);
        assertRejected(() -> service.transition(admin, ID, new Transition("CANCELLED", "Lý do", 0L, null)),
                409, "INVALID_ORDER_TRANSITION");

        order("PENDING", 0);
        service.transition(admin, ID, new Transition("CONFIRMED", null, 0L, null));
        verify(orders).updateStatus(ORDER, "CONFIRMED");
        verify(orders).insertStatusHistory(ORDER, ADMIN, "STATUS_CHANGED", "PENDING", "CONFIRMED", null);
    }

    @Test
    void cancellingNeedsAReasonAndCompletingNeedsCodReceived() {
        assertRejected(() -> service.transition(admin, ID, new Transition("CANCELLED", "  ", 0L, null)),
                422, "INVALID_INPUT");
        assertRejected(() -> service.transition(admin, ID, new Transition("LOST", null, 0L, null)),
                422, "INVALID_INPUT");

        order("SHIPPING", 2);
        assertRejected(() -> service.transition(admin, ID, new Transition("COMPLETED", null, 2L, false)),
                422, "INVALID_INPUT");
        service.transition(admin, ID, new Transition("COMPLETED", null, 2L, true));
        verify(orders).completeAndMarkPaid(ORDER);
    }

    @Test
    void increasingAQuantityTakesStockAndRecalculates() {
        order("CONFIRMED", 1);
        when(orders.findItem(ORDER, 10)).thenReturn(Optional.of(new OrderedItem("SKU-10", new BigDecimal("50000"), 2)));
        when(orders.categoryOf(10)).thenReturn(Optional.of(3L));
        when(orders.lockSellableStock(10, 3)).thenReturn(Optional.of(5));

        service.changeQuantity(admin, ID, "10", new QuantityChange(IntNode.valueOf(5), "Khách thêm", 1L));

        verify(orders).changeStock(10, -3);
        verify(orders).insertMovement(10, "SKU-10", ORDER, ADMIN, -3, "ORDER_ADJUSTED");
        verify(orders).updateItemQuantity(ORDER, 10, 5, new BigDecimal("250000"));
        verify(orders).recalculateTotals(ORDER);
    }

    @Test
    void quantityCannotExceedStockOrChangeAfterShipping() {
        order("PENDING", 0);
        when(orders.findItem(ORDER, 10)).thenReturn(Optional.of(new OrderedItem("SKU-10", new BigDecimal("50000"), 2)));
        when(orders.categoryOf(10)).thenReturn(Optional.of(3L));
        when(orders.lockSellableStock(10, 3)).thenReturn(Optional.of(1));
        assertRejected(() -> service.changeQuantity(admin, ID, "10", new QuantityChange(IntNode.valueOf(5), "Thêm", 0L)),
                422, "INSUFFICIENT_STOCK");

        order("SHIPPING", 0);
        assertRejected(() -> service.changeQuantity(admin, ID, "10", new QuantityChange(IntNode.valueOf(1), "Bớt", 0L)),
                409, "INVALID_ORDER_TRANSITION");
        assertRejected(() -> service.changeQuantity(admin, ID, "10", new QuantityChange(IntNode.valueOf(0), "Bớt", 0L)),
                422, "INVALID_QUANTITY");
        verify(orders, never()).updateItemQuantity(any(), anyLong(), anyInt(), any());
    }
}
