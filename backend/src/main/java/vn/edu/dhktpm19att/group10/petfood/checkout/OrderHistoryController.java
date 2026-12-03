package vn.edu.dhktpm19att.group10.petfood.checkout;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.OrderDetail;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.OrderPage;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** A customer's own orders. */
@Tag(name = "Đơn hàng")
@RestController
@RequestMapping("/api/v1/orders")
class OrderHistoryController {
    private final OrderQueryService orders;

    OrderHistoryController(OrderQueryService orders) {
        this.orders = orders;
    }

    @GetMapping
    ResponseEntity<?> list(Authentication authentication, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) return invalidPage();
        OrderPage result = orders.customerOrders(authentication, page, size);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{id}")
    OrderDetail detail(Authentication authentication, @PathVariable String id) {
        return orders.customerOrder(authentication, id);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<?> invalidPage() {
        return ApiError.of(400, "INVALID_QUERY", "Thông tin phân trang không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<?> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể xem đơn hàng.");
    }
}
