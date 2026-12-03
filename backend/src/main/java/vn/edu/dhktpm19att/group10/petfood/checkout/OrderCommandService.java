package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.*;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/**
 * Changes an existing order: customer cancellation of a PENDING order, admin status transitions (BR16) and
 * admin quantity edits (BR17). Every change locks the order row, checks its version and restores or takes
 * stock with an inventory movement and an order history entry.
 */
@Service
class OrderCommandService {
    // Allowed next statuses. COMPLETED and CANCELLED are final.
    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "PENDING", Set.of("CONFIRMED", "CANCELLED"),
            "CONFIRMED", Set.of("SHIPPING", "CANCELLED"),
            "SHIPPING", Set.of("COMPLETED"));
    private static final Set<String> EDITABLE = Set.of("PENDING", "CONFIRMED");

    private final AccountAccess access;
    private final OrderRepository orders;
    private final OrderQueryService queries;

    OrderCommandService(AccountAccess access, OrderRepository orders, OrderQueryService queries) {
        this.access = access;
        this.orders = orders;
        this.queries = queries;
    }

    @Transactional
    public Cancellation cancelByCustomer(Authentication auth, String id, CancelRequest request) {
        long actor = access.lockActiveBuyer(auth, "Tài khoản không thể hủy đơn.");
        UUID orderId = parseStrictId(id);
        var order = orders.lockOrder(orderId, actor).orElseThrow(OrderQueryService::notFound);
        if (order.version() != request.version()) throw reject(409, "VERSION_CONFLICT", "Đơn hàng đã thay đổi.");
        if (!"PENDING".equals(order.status())) {
            throw reject(409, "INVALID_ORDER_TRANSITION", "Chỉ có thể hủy đơn đang chờ.");
        }
        restoreStock(orderId, actor);
        orders.updateStatus(orderId, "CANCELLED");
        orders.insertStatusHistory(orderId, actor, "ORDER_CANCELLED", null, "CANCELLED", request.reason().strip());
        return new Cancellation(orderId, "CANCELLED", order.version() + 1);
    }

    @Transactional
    public OrderDetail transition(Authentication auth, String id, Transition request) {
        long admin = access.requireActiveAdmin(auth);
        String target = request.toStatus().strip();
        String reason = request.reason() == null ? "" : request.reason().strip();
        // A status that does not exist is bad input, not a transition the current state forbids.
        if (!OrderQueryService.STATUSES.contains(target)) {
            throw reject(422, "INVALID_INPUT", "Trạng thái đích không hợp lệ.");
        }
        if ("CANCELLED".equals(target) && reason.isEmpty()) {
            throw reject(422, "INVALID_INPUT", "Hủy đơn cần ghi lý do.");
        }
        UUID orderId = OrderQueryService.parseId(id);
        var order = orders.lockOrder(orderId, null).orElseThrow(OrderQueryService::notFound);
        if (order.version() != request.version()) throw versionConflict();
        if (!TRANSITIONS.getOrDefault(order.status(), Set.of()).contains(target)) {
            throw reject(409, "INVALID_ORDER_TRANSITION", "Không thể chuyển đơn từ " + order.status() + " sang "
                    + target + ".");
        }
        if ("COMPLETED".equals(target) && !Boolean.TRUE.equals(request.codReceived())) {
            throw reject(422, "INVALID_INPUT", "Cần xác nhận đã thu đủ tiền COD để hoàn thành đơn.");
        }

        if ("CANCELLED".equals(target)) restoreStock(orderId, admin);
        if ("COMPLETED".equals(target)) orders.completeAndMarkPaid(orderId);
        else orders.updateStatus(orderId, target);
        orders.insertStatusHistory(orderId, admin, "CANCELLED".equals(target) ? "ORDER_CANCELLED" : "STATUS_CHANGED",
                order.status(), target, reason.isEmpty() ? null : reason);
        return queries.detail(id, null);
    }

    @Transactional
    public OrderDetail changeQuantity(Authentication auth, String id, String productId, QuantityChange request) {
        long admin = access.requireActiveAdmin(auth);
        int quantity = quantity(request.quantity());
        UUID orderId = OrderQueryService.parseId(id);
        long product = parseProductId(productId);
        var order = orders.lockOrder(orderId, null).orElseThrow(OrderQueryService::notFound);
        if (order.version() != request.version()) throw versionConflict();
        if (!EDITABLE.contains(order.status())) {
            throw reject(409, "INVALID_ORDER_TRANSITION", "Chỉ sửa số lượng khi đơn đang chờ hoặc đã xác nhận.");
        }
        var item = orders.findItem(orderId, product).orElseThrow(OrderCommandService::missingItem);
        int delta = quantity - item.quantity();
        if (delta == 0) return queries.detail(id, null);

        if (delta > 0) reserve(product, delta);
        else orders.changeStock(product, -delta);
        orders.insertMovement(product, item.sku(), orderId, admin, -delta, "ORDER_ADJUSTED");
        orders.updateItemQuantity(orderId, product, quantity, item.unitPrice().multiply(BigDecimal.valueOf(quantity)));
        orders.recalculateTotals(orderId);
        orders.insertQuantityHistory(orderId, admin, order.status(), item.sku(), delta, request.reason().strip());
        return queries.detail(id, null);
    }

    /** Puts every line of a cancelled order back on sale, once. */
    private void restoreStock(UUID orderId, long actor) {
        for (var line : orders.stockLines(orderId)) {
            orders.changeStock(line.productId(), line.quantity());
            orders.insertMovement(line.productId(), line.sku(), orderId, actor, line.quantity(), "ORDER_CANCELLED");
        }
    }

    /** Takes extra units from stock. Locks category before SKU, the same order as checkout. */
    private void reserve(long product, int delta) {
        long category = orders.categoryOf(product).orElseThrow(OrderCommandService::unavailable);
        int stock = orders.lockSellableStock(product, category).orElseThrow(OrderCommandService::unavailable);
        if (stock < delta) throw reject(422, "INSUFFICIENT_STOCK", "Sản phẩm không đủ tồn kho để tăng số lượng.");
        orders.changeStock(product, -delta);
    }

    /** The customer endpoint accepts only the canonical UUID spelling, as before. */
    private static UUID parseStrictId(String id) {
        try {
            UUID orderId = UUID.fromString(id);
            if (!orderId.toString().equalsIgnoreCase(id)) throw OrderQueryService.notFound();
            return orderId;
        } catch (IllegalArgumentException exception) {
            throw OrderQueryService.notFound();
        }
    }

    private static long parseProductId(String productId) {
        if (!productId.matches("[1-9][0-9]{0,18}")) throw missingItem();
        try {
            return Long.parseLong(productId);
        } catch (NumberFormatException outOfRange) {
            throw missingItem();
        }
    }

    private static int quantity(JsonNode value) {
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()
                || value.intValue() < 1 || value.intValue() > 99) {
            throw reject(422, "INVALID_QUANTITY", "Số lượng phải là số nguyên từ 1 đến 99. Muốn bỏ cả đơn hãy hủy đơn.");
        }
        return value.intValue();
    }

    private static ApiException versionConflict() {
        return reject(409, "VERSION_CONFLICT", "Đơn hàng đã thay đổi. Hãy tải lại đơn.");
    }

    private static ApiException missingItem() {
        return reject(404, "ORDER_ITEM_NOT_FOUND", "Dòng hàng không thuộc đơn này.");
    }

    private static ApiException unavailable() {
        return reject(422, "PRODUCT_UNAVAILABLE", "Sản phẩm đã ngừng bán nên không thể tăng số lượng.");
    }

    private static ApiException reject(int status, String code, String message) {
        return new ApiException(status, code, message);
    }
}
