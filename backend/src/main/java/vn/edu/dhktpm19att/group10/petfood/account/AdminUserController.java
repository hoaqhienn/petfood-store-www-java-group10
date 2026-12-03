package vn.edu.dhktpm19att.group10.petfood.account;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.account.AccountDtos.UserResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;
import vn.edu.dhktpm19att.group10.petfood.common.PageResponse;

/** Admin user management (F08). */
@Tag(name = "Quản trị: người dùng")
@RestController
@RequestMapping("/api/v1/admin/users")
class AdminUserController {
    private final AdminUserService users;

    AdminUserController(AdminUserService users) {
        this.users = users;
    }

    @GetMapping
    PageResponse<UserResponse> list(Authentication auth, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) String status, @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return users.list(auth, q, status, role, page, size);
    }

    @GetMapping("/{id}")
    UserResponse detail(Authentication auth, @PathVariable String id) {
        return users.detail(auth, id);
    }

    @PatchMapping("/{id}")
    UserResponse update(Authentication auth, @PathVariable String id, @RequestBody JsonNode body) {
        return users.update(auth, id, body);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(Authentication auth, @PathVariable String id) {
        users.delete(auth, id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> malformed() {
        return ApiError.of(400, "INVALID_REQUEST", "Yêu cầu không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể xử lý tài khoản.");
    }
}
