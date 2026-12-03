package vn.edu.dhktpm19att.group10.petfood.account;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.account.AccountDtos.NotificationResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;
import vn.edu.dhktpm19att.group10.petfood.common.PageResponse;

/** Admin view of the email outbox (BR19–BR20). */
@Tag(name = "Quản trị: thông báo")
@RestController
@RequestMapping("/api/v1/admin/notifications")
class AdminNotificationController {
    private final NotificationService notifications;

    AdminNotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    PageResponse<NotificationResponse> list(Authentication auth, @RequestParam(required = false) String status,
            @RequestParam(required = false) String type, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notifications.list(auth, status, type, page, size);
    }

    /** Queues another send; the worker delivers it later, so the answer is 202 Accepted. */
    @PostMapping("/{id}/retries")
    @ResponseStatus(HttpStatus.ACCEPTED)
    NotificationResponse retry(Authentication auth, @PathVariable String id) {
        return notifications.retry(auth, id);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> invalidQuery() {
        return ApiError.of(400, "INVALID_QUERY", "Bộ lọc hoặc phân trang không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể xem email.");
    }
}
