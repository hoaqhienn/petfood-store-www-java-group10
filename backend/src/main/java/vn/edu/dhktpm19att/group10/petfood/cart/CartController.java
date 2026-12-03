package vn.edu.dhktpm19att.group10.petfood.cart;

import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.cart.CartService.CartView;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** The Session cart, for guests and signed-in users, plus the CSRF token the SPA needs before any write. */
@Tag(name = "Giỏ hàng")
@RestController
@RequestMapping("/api/v1")
class CartController {
    private final CartService carts;

    CartController(CartService carts) {
        this.carts = carts;
    }

    @GetMapping("/auth/csrf")
    Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken(), "headerName", token.getHeaderName());
    }

    @GetMapping("/cart")
    CartView get(HttpSession session) {
        return carts.get(session);
    }

    @PostMapping("/cart/items")
    CartView add(HttpSession session, @RequestBody AddItem request) {
        return carts.add(session, request.productId(), request.quantity(), request.expectedRevision());
    }

    @PatchMapping("/cart/items/{productId}")
    CartView update(HttpSession session, @PathVariable String productId, @RequestBody UpdateItem request) {
        return carts.update(session, productId, request.quantity(), request.expectedRevision());
    }

    @DeleteMapping("/cart/items/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(HttpSession session, @PathVariable String productId, @RequestParam long expectedRevision) {
        carts.remove(session, productId, expectedRevision);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    ResponseEntity<ApiError> malformed() {
        return ApiError.of(400, "INVALID_REQUEST", "Thông tin giỏ hàng không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Giỏ hàng tạm thời chưa khả dụng.");
    }

    record AddItem(String productId, JsonNode quantity, JsonNode expectedRevision) {}
    record UpdateItem(JsonNode quantity, JsonNode expectedRevision) {}
}
