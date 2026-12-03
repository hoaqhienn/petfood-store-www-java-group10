package vn.edu.dhktpm19att.group10.petfood.checkout;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.PreviewRequest;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.Quote;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

@Tag(name = "Đơn hàng")
@RestController
@RequestMapping("/api/v1/checkout")
class CheckoutPreviewController {
    private final CheckoutService checkout;

    CheckoutPreviewController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    @PostMapping("/preview")
    Quote preview(@Valid @RequestBody PreviewRequest request, Authentication authentication, HttpSession session) {
        return checkout.preview(authentication, request.cartRevision(), session);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalidInput() {
        return ApiError.of(422, "INVALID_INPUT", "Phiên bản giỏ hàng không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể báo giá.");
    }
}
