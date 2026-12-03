package vn.edu.dhktpm19att.group10.petfood.tracking;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** Admin dashboard (F16). Numbers and their definitions come from {@link AnalyticsService}. */
@Tag(name = "Quản trị: thống kê")
@RestController
@RequestMapping("/api/v1/admin/analytics")
class AdminAnalyticsController {
    private final AnalyticsService analytics;

    AdminAnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping
    AnalyticsService.Report analytics(Authentication auth, @RequestParam(required = false) LocalDate dateFrom,
            @RequestParam(required = false) LocalDate dateTo, @RequestParam(defaultValue = "false") boolean includeDemo) {
        return analytics.report(auth, dateFrom, dateTo, includeDemo);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, java.time.DateTimeException.class})
    ResponseEntity<ApiError> invalid() {
        return ApiError.of(400, "INVALID_QUERY", "Khoảng ngày không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể tính số liệu.");
    }
}
