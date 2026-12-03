package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.util.Set;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.*;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/** Reads orders: a customer sees only their own (BR15), an active admin sees all. */
@Service
class OrderQueryService {
    static final Set<String> STATUSES = Set.of("PENDING", "CONFIRMED", "SHIPPING", "COMPLETED", "CANCELLED");
    private static final String LOCKED = "Tài khoản không thể xem đơn hàng.";

    private final AccountAccess access;
    private final OrderRepository orders;

    OrderQueryService(AccountAccess access, OrderRepository orders) {
        this.access = access;
        this.orders = orders;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderPage customerOrders(Authentication auth, int page, int size) {
        long actor = access.requireActiveBuyer(auth, LOCKED);
        long total = orders.countByCustomer(actor);
        var items = orders.findByCustomer(actor, size, (long) page * size);
        return new OrderPage(items, page, size, total, CheckoutDtos.totalPages(total, size));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderDetail customerOrder(Authentication auth, String id) {
        long actor = access.requireActiveBuyer(auth, LOCKED);
        return detail(id, actor);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminPage adminOrders(Authentication auth, AdminFilter filter, int page, int size) {
        access.requireActiveAdmin(auth);
        // An empty filter from a form (status=) means "no filter", not an invalid value.
        String status = filter.status() != null && filter.status().isBlank() ? null : filter.status();
        if (page < 0 || size < 1 || size > 100
                || (filter.orderCode() != null && filter.orderCode().length() > 100)
                || (filter.customer() != null && filter.customer().length() > 254)
                || (status != null && !STATUSES.contains(status))
                || (filter.dateFrom() != null && filter.dateTo() != null && filter.dateFrom().isAfter(filter.dateTo()))) {
            throw new ApiException(400, "INVALID_QUERY", "Bộ lọc hoặc phân trang không hợp lệ.");
        }
        return orders.search(new AdminFilter(filter.orderCode(), filter.customer(), status,
                filter.dateFrom(), filter.dateTo()), page, size);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderDetail adminOrder(Authentication auth, String id) {
        access.requireActiveAdmin(auth);
        return detail(id, null);
    }

    /** Joins the caller's transaction; customerId null means any customer (admin). */
    OrderDetail detail(String id, Long customerId) {
        return orders.findDetail(parseId(id), customerId).orElseThrow(OrderQueryService::notFound);
    }

    /** An id that is not a UUID cannot exist, so it is reported like a missing order. */
    static UUID parseId(String id) {
        if (!id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) throw notFound();
        return UUID.fromString(id);
    }

    static ApiException notFound() {
        return new ApiException(404, "ORDER_NOT_FOUND", "Không tìm thấy đơn hàng.");
    }
}
