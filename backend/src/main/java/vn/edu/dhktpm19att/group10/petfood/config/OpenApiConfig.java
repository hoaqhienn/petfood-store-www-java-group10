package vn.edu.dhktpm19att.group10.petfood.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI document served at /v3/api-docs and rendered by Swagger UI at /swagger-ui.html.
 * Paths and schemas come from the controllers; this only adds the title and the two ways a call is authorised.
 */
@Configuration
class OpenApiConfig {
    static final String SESSION = "session";
    static final String CSRF = "csrf";

    private static final String DESCRIPTION = """
            REST API của cửa hàng PetFood (Nhóm 10).

            **Đăng nhập bằng Session, không dùng JWT.** Trình duyệt giữ cookie `SESSION`; Swagger UI chạy cùng \
            origin với backend nên cookie tự đi kèm mọi request.

            **Gọi API ghi (POST/PUT/PATCH/DELETE) từ Swagger UI:**
            1. `GET /api/v1/auth/csrf` rồi chép giá trị `token`.
            2. Bấm **Authorize**, dán token vào ô `csrf` (header `X-CSRF-TOKEN`).
            3. `POST /api/v1/auth/login`. Đăng nhập đổi Session, nên gọi lại bước 1 và 2 để lấy token mới.

            Lỗi luôn là JSON `{code, message, fieldErrors, traceId}` với `code` ổn định như `AUTH_REQUIRED`, \
            `CSRF_INVALID`, `INVALID_INPUT`, `VERSION_CONFLICT`. Danh sách đầy đủ xem `docs/API_CONTRACT.md`.
            """;

    @Bean
    OpenAPI petfoodOpenApi() {
        return new OpenAPI()
                .info(new Info().title("PetFood API").version("v1").description(DESCRIPTION))
                .components(new Components()
                        .addSecuritySchemes(SESSION, new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE).name("SESSION")
                                .description("Cookie Session do Spring Session cấp sau khi đăng nhập."))
                        .addSecuritySchemes(CSRF, new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER).name("X-CSRF-TOKEN")
                                .description("Token lấy từ GET /api/v1/auth/csrf, bắt buộc cho mọi request ghi.")))
                .addSecurityItem(new SecurityRequirement().addList(SESSION).addList(CSRF));
    }
}
