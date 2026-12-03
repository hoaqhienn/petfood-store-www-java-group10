package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.AdminFilter;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.AdminPage;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.OrderDetail;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** Admin order search and detail. */
@Tag(name = "Quản trị: đơn hàng")
@RestController
@RequestMapping("/api/v1/admin/orders")
class AdminOrderController {
    private final OrderQueryService orders;

    AdminOrderController(OrderQueryService orders) {
        this.orders = orders;
    }

    @GetMapping
    AdminPage list(Authentication auth, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String orderCode,
            @RequestParam(required = false) String customer, @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate dateFrom, @RequestParam(required = false) LocalDate dateTo) {
        return orders.adminOrders(auth, new AdminFilter(orderCode, customer, status, dateFrom, dateTo), page, size);
    }

    @GetMapping("/{id}")
    OrderDetail detail(Authentication auth, @PathVariable String id) {
        return orders.adminOrder(auth, id);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, java.time.DateTimeException.class})
    ResponseEntity<?> invalid() {
        return ApiError.of(400, "INVALID_QUERY", "Bộ lọc hoặc phân trang không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<?> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể xem đơn hàng.");
    }
}
