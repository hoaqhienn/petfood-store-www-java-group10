# Kiểm chứng

## Chiến lược kiểm thử backend

| Loại | Công cụ | Phạm vi | Cần DB/Redis |
|---|---|---|---|
| Unit test Service | JUnit 5 + Mockito (`*ServiceTest`, `*InputTest`) | Quy tắc nghiệp vụ, repository được mock: đăng ký/đăng nhập, quản trị tài khoản, giỏ hàng, hồ sơ thú cưng, catalog, kiểm tra dữ liệu admin catalog, xem/hủy/chuyển trạng thái/sửa số lượng đơn | Không |
| Test lát cắt Controller | `@WebMvcTest` + `@MockitoBean` + Spring Security test (`*ControllerTest`) | Route, phân quyền 401/403, CSRF, validation 400/415/422, mã trạng thái 201/204 + `Location`, ánh xạ `ApiException` sang body lỗi | Không |
| Integration test | `@SpringBootTest` + MockMvc, `@Tag("integration")` (`*IntegrationTest`) | Mọi endpoint xuyên Controller → Service → PostgreSQL/Redis: Flyway, khóa tồn kho đồng thời, Session, JPA | Có |
| Kiểm thử biên HTTP | `scripts/edge-cases.py` | 222 trường hợp trên stack Docker đang chạy | Có (stack) |

`gradlew test` chạy hai loại đầu; `gradlew test -PintegrationTests` chạy tất cả. CI chạy với `-PintegrationTests`.

## Kiểm thử trường hợp lỗi

Phần lớn test kiểm tra đường lỗi, không chỉ đường thành công. Mỗi ca lỗi khẳng định cả mã HTTP lẫn `code` trong body, và với ca ghi dữ liệu thì kiểm tra thêm là dữ liệu không đổi (repository không được gọi, tồn kho/giỏ/đơn giữ nguyên).

| Nhóm lỗi | Mã | Ví dụ test |
|---|---|---|
| Chưa đăng nhập, sai vai trò, tài khoản bị khóa | 401, 403 `ADMIN_REQUIRED` / `ACCOUNT_LOCKED` | `PetProfileControllerTest`, `AdminUserControllerTest`, `OrderQueryServiceTest`, `AdminCatalogIntegrationTest` |
| Thiếu CSRF, JSON hỏng, sai Content-Type, sai method, URI lạ | 403, 400, 415, 405, 404 | `PetProfileControllerTest`, `InfoControllerTest`, `RestConventionsIntegrationTest` |
| Dữ liệu vào không hợp lệ: trường lạ (mass-assignment), thiếu trường, sai kiểu, ngoài khoảng, slug/SKU/URL ảnh/giá sai | 400, 422 `INVALID_INPUT` | `AdminCatalogInputTest`, `PetProfileServiceTest`, `AccountControllerTest`, `CartServiceTest` |
| Bộ lọc/phân trang sai | 400 `INVALID_QUERY` | `CatalogServiceTest`, `OrderQueryServiceTest`, `AdminOrderSearchIntegrationTest` |
| Id sai định dạng, không tồn tại, hoặc thuộc người khác | 404 | `CatalogServiceTest`, `OrderQueryServiceTest`, `PetProfileServiceTest`, `AdminUserServiceTest` |
| Xung đột: version cũ, trùng email/SKU/slug, idempotency key, giá đổi khi đặt, chuyển trạng thái sai, xóa dữ liệu đang được tham chiếu | 409 | `AdminUserServiceTest`, `OrderCommandServiceTest`, `CheckoutRulesIntegrationTest`, `AdminCatalogIntegrationTest` |
| Vi phạm nghiệp vụ: hết hàng, giỏ rỗng, quá 99 hoặc 50 sản phẩm, tồn kho âm | 422 | `CartServiceTest`, `CheckoutRulesIntegrationTest`, `OrderCommandServiceTest`, `AdminCatalogIntegrationTest` |
| Hạ tầng lỗi: mất DB/Redis, SMTP lỗi, model AI lỗi, tranh chấp đồng thời | 503, fallback, đúng một đơn | `PetProfileControllerTest`, `ConcurrentCheckoutIntegrationTest`, `AdminNotificationIntegrationTest`, `AssistantIntegrationTest`, `CartTabsIntegrationTest` |

## Đã chạy tại máy phát triển (03/12/2026)

- `gradlew test`: 101 unit/slice test pass, không cần Docker.
- `gradlew test -PintegrationTests`: 169 test pass (101 + 68 integration, gồm `OpenApiIntegrationTest` cho `/v3/api-docs` và Swagger UI).
- `scripts/edge-cases.py`: 222/222 pass trên stack Docker.
- Frontend: `pnpm build` thành công, `pnpm test` 8/8.

## Kiểm chứng qua CI

Workflow `.github/workflows/ci.yml` có ba job:

1. Backend build + kiểm thử API + PostgreSQL/pgvector/Redis Session.
2. Frontend cài dependency theo lockfile + TypeScript + build.
3. Docker Compose build/khởi động toàn stack + smoke test frontend, API proxy và health.

**Cả ba job đã pass** cho commit `d2c24b0398a9e8f7720f902d616a92257059c1de` tại [lần chạy CI 41328277688](https://github.com/hoaqhienn/petfood-store-www-java-group10/actions/runs/41328277688). Full-stack Docker đã khởi động và smoke test thành công trên GitHub runner Linux. Những thay đổi sau đó cần xem kết quả CI tương ứng.

## Giới hạn

Chưa có kiểm thử gửi email qua SMTP thật hoặc gọi API AI thật; client AI được mock trong test (cả khi bật lẫn khi tắt).
