package vn.edu.dhktpm19att.group10.petfood.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps business rejections from the service layer and Spring MVC's own errors (404 unknown route, 405 wrong
 * method with an Allow header, 415 wrong Content-Type, 400 unreadable body...) to the common error body.
 * Controller-specific handlers (validation messages, 503 wording) stay in each controller and take precedence.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> rejected(ApiException error) {
        return ApiError.of(error.status(), error.code(), error.getMessage());
    }

    /** A row changed between read and write (@Version check failed at flush). */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ApiError> versionConflict() {
        return ApiError.of(409, "VERSION_CONFLICT", "Dữ liệu đã thay đổi. Hãy tải lại.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable(DataAccessException error) {
        log.warn("Database or Redis unavailable", error);
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Dịch vụ tạm thời chưa sẵn sàng.");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception error) {
        log.error("Unhandled error", error);
        return ApiError.of(500, "INTERNAL_ERROR", "Đã có lỗi xảy ra. Hãy thử lại sau.");
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception error, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        // The client accepts no JSON, so there is no error body it could read.
        if (status.value() == 406) return ResponseEntity.status(status).headers(headers).build();
        ApiError apiError = switch (status.value()) {
            case 404 -> ApiError.body("NOT_FOUND", "Không tìm thấy tài nguyên.");
            case 405 -> ApiError.body("METHOD_NOT_ALLOWED", "Tài nguyên này không hỗ trợ phương thức HTTP đã gửi.");
            case 415 -> ApiError.body("UNSUPPORTED_MEDIA_TYPE", "Nội dung gửi lên phải là JSON.");
            default -> status.is5xxServerError()
                    ? ApiError.body("INTERNAL_ERROR", "Đã có lỗi xảy ra. Hãy thử lại sau.")
                    : ApiError.body("INVALID_REQUEST", "Yêu cầu không hợp lệ.");
        };
        if (status.is5xxServerError()) log.error("Request failed", error);
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON).body(apiError);
    }
}
