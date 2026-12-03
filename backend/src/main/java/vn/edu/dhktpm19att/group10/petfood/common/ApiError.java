package vn.edu.dhktpm19att.group10.petfood.common;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;

/** The error body every endpoint returns: {@code {code, message, fieldErrors, traceId}}. */
public record ApiError(String code, String message, List<Map<String, String>> fieldErrors, String traceId) {

    public static ResponseEntity<ApiError> of(int status, String code, String message) {
        return of(status, code, message, List.of());
    }

    public static ResponseEntity<ApiError> of(int status, String code, String message,
            List<Map<String, String>> fieldErrors) {
        return ResponseEntity.status(status)
                .body(new ApiError(code, message, fieldErrors, UUID.randomUUID().toString()));
    }

    /** The body alone, for callers that build the response themselves. */
    public static ApiError body(String code, String message) {
        return new ApiError(code, message, List.of(), UUID.randomUUID().toString());
    }
}
