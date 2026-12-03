# PetFood

**Good food. Happy pets.** Website giới thiệu và bán thức ăn chó mèo, ưu tiên tối giản, nhanh và tiện lợi.

Đồ án **Lập trình WWW (Java)** · Lớp **DHKTPM19ATT** · **Nhóm 10** · **Đề tài 42**.
Thời gian dự kiến: **01–30/11/2026**.

## Chức năng

| Phần | Backend (API) | Frontend |
|---|---|---|
| Hạ tầng: PostgreSQL + pgvector, Redis Session, Flyway, Mailpit, Docker Compose, CI | Có | Có |
| Catalog: danh mục, danh sách có lọc, chi tiết, ẩn sản phẩm ngừng bán | Có | Có |
| Giỏ hàng guest trong Redis Session, revision chống ghi đè, CSRF | Có | Có |
| Đăng ký, đăng nhập/đăng xuất Session, `/me`, phân quyền CUSTOMER/ADMIN | Có | Có |
| Xem trước checkout COD, đặt đơn (trừ tồn, chống gửi lặp) | Có | Có |
| Email đăng ký/xác nhận đơn qua outbox, tự thử lại | Có | — |
| Lịch sử, chi tiết đơn và hủy đơn `PENDING` của khách | Có | Có |
| Quản trị đơn, người dùng, danh mục/sản phẩm, tồn kho, email lỗi, dashboard | Có | Có |
| Tài khoản ADMIN đầu tiên từ cấu hình local | Có | — |
| Hồ sơ thú cưng của khách | Có | Có |
| Tìm kiếm ngữ nghĩa và trợ lý tư vấn (Gemini + pgvector, tự chuyển sang tìm từ khóa khi AI tắt/lỗi) | Có (chưa chạy thử với key thật) | Có |
| Tracking có xin đồng ý, gợi ý sản phẩm, dashboard funnel/CTR | Có | Có |
| Dữ liệu demo: 30 sản phẩm, đơn đủ trạng thái, sự kiện tracking demo | Có | — |

Trạng thái từng kịch bản nghiệm thu AC01–AC36 xem ở [ACCEPTANCE.md](docs/ACCEPTANCE.md#trạng-thái-kiểm-chứng-ngày-1611); kết quả kiểm thử ở [VERIFICATION.md](docs/VERIFICATION.md).

## Công nghệ

| Thành phần | Lựa chọn |
|---|---|
| Backend | Java 17, Spring Boot 3.5.16, Spring Security, Spring Data JPA, Gradle Wrapper 8.14.3 |
| Frontend | React 19, TypeScript, Vite, pnpm 11.25.0 |
| Dữ liệu | PostgreSQL 17 + pgvector; Flyway quản lý migration |
| Session | Spring Session + Redis 7.4 |
| Email local | Mailpit; có cấu hình SMTP thật qua biến môi trường |
| AI | Gemini (chat + embedding) và pgvector, mặc định tắt |
| Chạy local | Docker Compose; hoặc chạy backend/frontend bằng IDE/terminal |

## Cài đặt và chạy

### 1. Yêu cầu

| Cách chạy | Cần cài |
|---|---|
| A. Toàn bộ trong Docker (khuyên dùng) | Git, Docker Desktop đang chạy **Linux containers** |
| B. Chạy dev (hot reload) | Như cách A, thêm JDK **17**, Node.js **22.12+**, pnpm **11.25.0** |

Không cần cài Gradle: dùng `gradlew.bat` (Windows) hoặc `./gradlew` (macOS/Linux) có sẵn trong `backend/`.

```powershell
docker version
java -version          # chỉ cần cho cách B
node --version         # chỉ cần cho cách B
npm install -g pnpm@11.25.0
```

### 2. Lấy mã nguồn và tạo `.env`

```powershell
git clone https://github.com/hoaqhienn/petfood-store-www-java-group10.git
cd petfood-store-www-java-group10
Copy-Item .env.example .env
```

macOS/Linux: dùng `cp .env.example .env`.

Mở `.env` và điền thêm (file này đã nằm trong `.gitignore`, không commit):

```dotenv
# Tài khoản ADMIN đầu tiên, tạo một lần khi backend khởi động. Mật khẩu 8–64 ký tự do bạn tự chọn.
PETFOOD_ADMIN_EMAIL=admin@petfood.local
PETFOOD_ADMIN_PASSWORD=<mật khẩu của bạn>

# Tùy chọn: nạp dữ liệu demo (30 sản phẩm, 6 đơn, sự kiện tracking). Chỉ dùng cho DB local.
PETFOOD_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/demo
```

Các giá trị còn lại trong `.env.example` dùng được ngay cho local. Muốn bật trợ lý AI, xem [mục 10 trong LOCAL_DEVELOPMENT.md](docs/LOCAL_DEVELOPMENT.md#10-bật-trợ-lý-ai-gemini); khi tắt, tìm kiếm vẫn chạy bằng từ khóa.

### 3. Cách A: chạy toàn bộ trong Docker

```powershell
docker compose --profile app up --build -d --wait
docker compose --profile app ps
```

Lần đầu mất vài phút để tải image và dependency. `--wait` chờ đến khi PostgreSQL, Redis và backend healthy, frontend đã chạy. Mở:

| Dịch vụ | Địa chỉ |
|---|---|
| Website | http://localhost:5173 |
| Trang quản trị | http://localhost:5173/admin |
| Hộp thư Mailpit (email đăng ký, xác nhận đơn) | http://localhost:8025 |
| API giới thiệu | http://localhost:8080/api/v1/info |
| Tài liệu API (Swagger UI) | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Health check | http://localhost:8080/actuator/health |

Thử nhanh: đăng ký tài khoản khách ở `/register`, thêm sản phẩm vào giỏ, đặt đơn COD, rồi xem email xác nhận trong Mailpit. Đăng nhập bằng tài khoản ADMIN trong `.env` để vào `/admin` xác nhận và giao đơn.

Sau khi sửa mã nguồn, chạy lại lệnh `up` với `--build`. Chế độ này không hot reload.

### 4. Cách B: chạy dev với hot reload

Hạ tầng vẫn chạy trong Docker; backend và frontend chạy trực tiếp trên máy. Nếu đã chạy cách A, dừng trước bằng `docker compose --profile app down` để tránh trùng cổng 8080/5173.

```powershell
docker compose up -d --wait postgres redis mailpit
```

Terminal 1, backend tại http://localhost:8080:

```powershell
cd backend
$env:PETFOOD_ADMIN_EMAIL='admin@petfood.local'
$env:PETFOOD_ADMIN_PASSWORD='<mật khẩu của bạn>'
$env:PETFOOD_FLYWAY_LOCATIONS='classpath:db/migration,classpath:db/demo'   # tùy chọn: dữ liệu demo
.\gradlew.bat bootRun
```

Terminal 2, frontend tại http://localhost:5173:

```powershell
cd frontend
pnpm install --frozen-lockfile
pnpm dev
```

Lưu ý:

- **Spring Boot không đọc file `.env`.** Khi chạy ngoài Docker, đặt biến môi trường trong terminal hoặc cấu hình Run của IDE như trên. Mặc định backend kết nối PostgreSQL `localhost:5432` (DB/user `petfood`, mật khẩu `petfood_local_only`) và Redis `localhost:6379`, khớp `.env.example`. Nếu đổi các giá trị này trong `.env`, đặt thêm `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_PORT` cho backend.
- Vite chuyển `/api` sang `localhost:8080`. Mở trang bằng http://localhost:5173 và giữ nguyên hostname đó để cookie Session không bị mất.
- macOS/Linux: dùng `export TÊN=giá-trị` thay cho `$env:TÊN='giá-trị'` và `./gradlew bootRun`.

### 5. Chạy kiểm thử

```powershell
cd backend
.\gradlew.bat test                                    # unit test Service + test Controller, không cần Docker
.\gradlew.bat test -PintegrationTests --rerun-tasks   # thêm integration test, cần PostgreSQL/Redis ở cách B

cd ..\frontend
pnpm test
pnpm build
```

Integration test ghi dữ liệu vào DB đang cấu hình; nếu DB local có dữ liệu cần giữ, trỏ `DB_URL` sang một DB riêng. Có thể thử toàn bộ API bằng Postman/Newman, xem [mục 11 trong LOCAL_DEVELOPMENT.md](docs/LOCAL_DEVELOPMENT.md#11-thử-api-bằng-postman).

### 6. Dừng và reset

```powershell
docker compose --profile app logs -f backend   # xem log backend
docker compose --profile app down              # dừng, giữ dữ liệu
docker compose --profile app down -v           # dừng và XÓA toàn bộ dữ liệu local
```

Chỉ dùng `down -v` khi chủ động muốn làm lại từ đầu, ví dụ sau khi đổi mật khẩu PostgreSQL trong `.env` hoặc muốn bỏ dữ liệu demo.

### 7. Lỗi thường gặp

| Triệu chứng | Cách xử lý |
|---|---|
| `docker` báo không kết nối được Engine | Mở Docker Desktop, chờ trạng thái Engine running |
| Cổng 5432, 6379, 8080 hoặc 5173 đã bị dùng | Dừng tiến trình đang chiếm cổng, hoặc đổi cổng trong `.env` |
| PostgreSQL báo sai mật khẩu sau khi sửa `.env` | Volume cũ giữ mật khẩu ban đầu; `down -v` nếu bỏ được dữ liệu |
| Backend dừng ngay khi khởi động | Xem log; thường do `PETFOOD_ADMIN_EMAIL` sai định dạng hoặc mật khẩu ngoài 8–64 ký tự |
| Không có sản phẩm nào | Chưa bật `PETFOOD_FLYWAY_LOCATIONS` dữ liệu demo, hoặc tự tạo sản phẩm trong `/admin` |
| Java sai phiên bản | Chọn JDK 17 trong `JAVA_HOME` và Gradle JVM của IDE |

Chi tiết hơn: [LOCAL_DEVELOPMENT.md](docs/LOCAL_DEVELOPMENT.md).

## Cấu trúc repo

```text
backend/
  src/main/java/.../petfood/
    account/             # Đăng ký, đăng nhập, /me, quản trị người dùng, email outbox
    assistant/           # Tìm kiếm ngữ nghĩa, trợ lý tư vấn Gemini
    cart/                # Giỏ hàng trong Redis Session
    catalog/             # Danh mục, sản phẩm, quản trị catalog và tồn kho
    checkout/            # Xem trước, đặt/hủy đơn COD, lịch sử, quản trị đơn
    pet/                 # Hồ sơ thú cưng
    tracking/            # Đồng ý tracking, sự kiện, gợi ý, dashboard
    config/, common/     # Spring Security, xử lý lỗi chung
    system/              # API giới thiệu
  src/main/resources/
    db/migration/        # Flyway V1–V10
    db/demo/             # Dữ liệu demo (bật qua PETFOOD_FLYWAY_LOCATIONS)
  src/test/              # Unit, Controller và integration test
frontend/
  src/app/               # App, routing, CSS chung
  src/components/        # Header, Footer, Hero, thẻ sản phẩm
  src/features/          # catalog, cart, account, orders, pets, assistant, tracking, admin
  src/shared/            # API client dùng đường dẫn tương đối
  tests/                 # Test API client giỏ hàng (node --test)
database/schema.sql      # Script tạo CSDL gộp, sinh từ migration V1–V10
docs/                    # Thiết kế, chạy local, kiểm thử, Postman collection
scripts/                 # Kiểm thử biên HTTP, smoke test COD + email
.github/                 # CI, mẫu PR và issue
compose.yaml
.env.example
```

**Script tạo CSDL.** Khi chạy ứng dụng, backend tự tạo bảng bằng Flyway nên không cần chạy script tay. File [database/schema.sql](database/schema.sql) gộp toàn bộ cấu trúc (14 bảng, extension `vector`) để đọc hoặc tạo CSDL riêng:

```powershell
docker compose up -d --wait postgres
docker compose exec postgres createdb -U petfood petfood_manual
Get-Content database/schema.sql -Raw | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U petfood -d petfood_manual
```

Không nạp file này vào database `petfood` mà backend dùng, vì Flyway sẽ từ chối schema đã có bảng nhưng chưa có lịch sử migration. Khi thêm migration mới, sinh lại file này.

## Tài liệu và thành viên

- [Danh mục và đặc tả use case](docs/USE_CASES.md)
- [Use Case Diagram và lộ trình UML](docs/design/README.md)
- [Activity Diagram — 8 luồng P0](docs/design/activities/README.md)
- [Hướng dẫn phát triển local và xử lý lỗi](docs/LOCAL_DEVELOPMENT.md)
- [Kiến trúc và quyết định kỹ thuật](docs/ARCHITECTURE.md)
- [Yêu cầu môn học và phạm vi](docs/REQUIREMENTS.md)
- [Quy tắc nghiệp vụ và quyết định cần review](docs/BUSINESS_RULES.md)
- [Ràng buộc ứng dụng và kết quả rà soát](docs/CONSTRAINTS.md)
- [Mô hình dữ liệu](docs/DOMAIN_MODEL.md)
- [Hợp đồng API](docs/API_CONTRACT.md); tài liệu OpenAPI sinh từ code ở http://localhost:8080/swagger-ui.html khi backend đang chạy
- [Kịch bản nghiệm thu](docs/ACCEPTANCE.md)
- [Lộ trình và phân công](docs/ROADMAP.md)
- [Quy tắc làm việc nhóm](CONTRIBUTING.md)
- [Kết quả kiểm thử](docs/VERIFICATION.md)

| Thành viên | Phụ trách chính |
|---|---|
| Hoàng Hiện | Backend, CSDL, hạ tầng, tích hợp AI |
| Anh Minh | Frontend khách hàng, quản trị, trải nghiệm người dùng |

Cả hai có thể làm chéo; người còn lại review trước khi merge.

Không commit `.env`, mật khẩu thật, API key, dữ liệu khách hàng hoặc file build. Cấu hình Docker hiện tại chỉ dành cho local, bind các cổng vào `127.0.0.1`.
