package vn.edu.dhktpm19att.group10.petfood.checkout;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.CancelRequest;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.Cancellation;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

@Tag(name = "Đơn hàng")
@RestController
@RequestMapping("/api/v1/orders")
class OrderCancellationController {
    private final OrderCommandService commands;

    OrderCancellationController(OrderCommandService commands) {
        this.commands = commands;
    }

    /** Creates the cancellation of a PENDING order (the order resource itself is not deleted). */
    @PostMapping("/{id}/cancellation")
    Cancellation cancel(Authentication authentication, @PathVariable String id,
            @Valid @RequestBody CancelRequest request) {
        return commands.cancelByCustomer(authentication, id, request);
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<?> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể hủy đơn.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> invalid() {
        return ApiError.of(422, "INVALID_INPUT", "Thông tin hủy đơn không hợp lệ.");
    }
}
