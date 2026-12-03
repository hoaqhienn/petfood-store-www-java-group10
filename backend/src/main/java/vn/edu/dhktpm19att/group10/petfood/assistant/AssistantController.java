package vn.edu.dhktpm19att.group10.petfood.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** Semantic search and the shopping assistant (F12–F13). Rules live in {@link AssistantService}. */
@Tag(name = "Tìm kiếm và trợ lý AI")
@RestController
@RequestMapping("/api/v1")
class AssistantController {
    private final AssistantService assistant;

    AssistantController(AssistantService assistant) {
        this.assistant = assistant;
    }

    @PostMapping("/search/semantic")
    AssistantService.SearchResult search(@RequestBody JsonNode body, HttpSession session) {
        return assistant.search(body, session);
    }

    @PostMapping("/assistant/messages")
    AssistantService.Reply ask(@RequestBody JsonNode body, Authentication auth, HttpSession session) {
        return assistant.ask(body, auth, session);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed() {
        return ApiError.of(400, "INVALID_REQUEST", "Nội dung yêu cầu không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể tìm sản phẩm.");
    }
}
