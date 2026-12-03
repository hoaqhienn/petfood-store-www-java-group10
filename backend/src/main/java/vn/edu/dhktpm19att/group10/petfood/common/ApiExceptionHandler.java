package vn.edu.dhktpm19att.group10.petfood.common;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps business rejections from the service layer to HTTP. Controller-specific handlers (validation messages,
 * 503 wording) stay in each controller and take precedence over this advice.
 */
@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> rejected(ApiException error) {
        return ApiError.of(error.status(), error.code(), error.getMessage());
    }
}
