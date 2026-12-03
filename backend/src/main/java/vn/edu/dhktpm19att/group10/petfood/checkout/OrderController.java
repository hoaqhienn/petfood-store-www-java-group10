package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.net.URI;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.OrderRequest;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;
import vn.edu.dhktpm19att.group10.petfood.config.RedisSessionFailureFilter;

@Tag(name = "Đơn hàng")
@RestController
@RequestMapping("/api/v1/orders")
class OrderController {
    private final CheckoutService checkout;

    OrderController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    @PostMapping
    ResponseEntity<?> place(@RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody OrderRequest body, Authentication authentication, HttpSession session,
            HttpServletRequest request) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}")) {
            return ApiError.of(400, "INVALID_REQUEST", "Idempotency-Key không hợp lệ.");
        }
        var result = checkout.place(authentication, key, body, session);
        int status = result.replay() ? 200 : 201;
        // Spring Session may also fail when persisting the session at the end of the request.
        RedisSessionFailureFilter.preserveOrderResponse(request, status, result.order());
        checkout.afterPlaced(result, body, authentication, session);
        // A replay returns the first order with 200; only a new order is "created".
        return result.replay() ? ResponseEntity.ok(result.order())
                : ResponseEntity.created(URI.create("/api/v1/orders/" + result.order().id())).body(result.order());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ResponseEntity<?> duplicateCart() {
        return ApiError.of(409, "CART_CHANGED", "Phiên bản giỏ này đã được đặt.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<?> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể xác nhận đơn.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> invalid() {
        return ApiError.of(422, "INVALID_INPUT", "Thông tin đặt hàng không hợp lệ.");
    }
}
