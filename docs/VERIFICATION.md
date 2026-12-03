# Kiểm chứng

## Chiến lược kiểm thử backend

| Loại | Công cụ | Phạm vi | Cần DB/Redis |
|---|---|---|---|
| Unit test Service | JUnit 5 + Mockito (`*ServiceTest`) | Quy tắc nghiệp vụ, repository được mock: đăng ký/đăng nhập, quản trị tài khoản, giỏ hàng, hồ sơ thú cưng, hủy/chuyển trạng thái/sửa số lượng đơn | Không |
| Test lát cắt Controller | `@WebMvcTest` + `@MockitoBean` + Spring Security test (`*ControllerTest`) | Route, phân quyền 401/403, CSRF, validation 400/415/422, mã trạng thái 201/204 + `Location`, ánh xạ `ApiException` sang body lỗi | Không |
| Integration test | `@SpringBootTest` + MockMvc, `@Tag("integration")` (`*IntegrationTest`) | Mọi endpoint xuyên Controller → Service → PostgreSQL/Redis: Flyway, khóa tồn kho đồng thời, Session, JPA | Có |
| Kiểm thử biên HTTP | `scripts/edge-cases.py` | 222 trường hợp trên stack Docker đang chạy | Có (stack) |

`gradlew test` chạy hai loại đầu; `gradlew test -PintegrationTests` chạy tất cả. CI chạy với `-PintegrationTests`.

## Đã chạy tại máy phát triển (03/12/2026)

- `gradlew test`: 52 unit/slice test pass, không cần Docker.
- `gradlew test -PintegrationTests`: 117 test pass (52 + 65 integration).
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
