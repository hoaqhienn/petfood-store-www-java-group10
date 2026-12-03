package vn.edu.dhktpm19att.group10.petfood.checkout;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.OrderDetail;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.QuantityChange;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.Transition;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** Admin commands that change an order: status transitions (BR16) and quantity edits (BR17). */
@Tag(name = "Quản trị: đơn hàng")
@RestController
@RequestMapping("/api/v1/admin/orders")
class AdminOrderCommandController {
    private final OrderCommandService commands;

    AdminOrderCommandController(OrderCommandService commands) {
        this.commands = commands;
    }

    @PostMapping("/{id}/transitions")
    OrderDetail transition(Authentication auth, @PathVariable String id, @Valid @RequestBody Transition request) {
        return commands.transition(auth, id, request);
    }

    @PatchMapping("/{id}/items/{productId}")
    OrderDetail changeQuantity(Authentication auth, @PathVariable String id, @PathVariable String productId,
            @Valid @RequestBody QuantityChange request) {
        return commands.changeQuantity(auth, id, productId, request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> invalid() {
        return ApiError.of(422, "INVALID_INPUT", "Thông tin cập nhật đơn không hợp lệ.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> malformed() {
        return ApiError.of(400, "INVALID_REQUEST", "Nội dung yêu cầu không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<?> dependency() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể cập nhật đơn.");
    }
}
