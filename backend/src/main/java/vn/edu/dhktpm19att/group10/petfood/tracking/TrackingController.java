package vn.edu.dhktpm19att.group10.petfood.tracking;

import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** Consent, behaviour events and recommendations (F14–F15). */
@Tag(name = "Tracking và gợi ý")
@RestController
@RequestMapping("/api/v1")
class TrackingController {
    private final TrackingService tracking;
    private final RecommendationService recommendations;

    TrackingController(TrackingService tracking, RecommendationService recommendations) {
        this.tracking = tracking;
        this.recommendations = recommendations;
    }

    @GetMapping("/consent")
    TrackingService.Consent consent(HttpSession session, Authentication auth) {
        return tracking.consent(session, auth);
    }

    @PutMapping("/consent")
    TrackingService.Consent updateConsent(@RequestBody JsonNode body, HttpSession session, Authentication auth) {
        return tracking.updateConsent(body, session, auth);
    }

    @PostMapping("/events")
    Map<String, Integer> events(@RequestBody JsonNode body, HttpSession session, Authentication auth) {
        return tracking.recordEvents(body, session, auth);
    }

    @GetMapping("/recommendations")
    RecommendationService.Recommendations recommendations(@RequestParam(defaultValue = "4") int limit,
            HttpSession session, Authentication auth) {
        return recommendations.recommend(limit, session, auth);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> malformed() {
        return ApiError.of(400, "INVALID_REQUEST", "Yêu cầu không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể xử lý.");
    }
}
