# Hợp đồng API dự thảo — 03/11/2026

> Tài liệu OpenAPI 3 sinh tự động từ controller: Swagger UI tại `http://localhost:8080/swagger-ui.html`, JSON tại `/v3/api-docs` (tắt bằng `API_DOCS_ENABLED=false`). File này giữ các quy ước và quy tắc nghiệp vụ mà OpenAPI không diễn tả được.

Đã triển khai GET `/api/v1/info`, `/actuator/health`, các route catalog, CSRF và giỏ Session. Các route nghiệp vụ khác là hợp đồng dự thảo. Gốc nghiệp vụ `/api/v1`. Frontend gọi qua same-origin proxy và gửi cookie Session cùng CSRF cho mutation.

## Quy ước

- JSON; id opaque string, datetime ISO-8601 UTC, tiền VND là chuỗi số nguyên (`"250000"`) để tránh làm tròn JS. Display giá do frontend định dạng, không tính tổng để quyết định thanh toán.
- List: `page` từ 0, `size` mặc định 20/tối đa 100, sort theo whitelist. Response `{items, page, size, totalElements, totalPages}`. Admin orders mặc định `createdAt,desc` rồi `id,desc`.
- URI là danh từ số nhiều theo tài nguyên (`/products/{id}`, `/me/pets/{id}`); hành động trên tài nguyên được mô hình hóa thành tài nguyên con (`/orders/{id}/cancellation`, `/admin/orders/{id}/transitions`, `/admin/products/{id}/stock-adjustments`, `/admin/notifications/{id}/retries`). Riêng `/auth/login|logout|register` giữ theo quy ước xác thực phổ biến.
- Phương thức: GET chỉ đọc; POST tạo mới hoặc tạo tài nguyên con; PATCH cập nhật một phần (kèm `version`); PUT thay toàn bộ (`/consent`); DELETE xóa.
- Thành công: GET/PATCH/PUT 200; tạo resource 201 kèm header `Location` trỏ tới resource mới (`/admin/categories/{id}`, `/admin/products/{id}`, `/me/pets/{id}`, `/orders/{id}`; đăng ký trỏ tới `/me`); DELETE/logout 204. POST tạo tài nguyên con có payload trả 200; checkout mới 201, replay 200. Gửi lại email trả 202 Accepted vì worker gửi sau.
- Lỗi: `{code, message, fieldErrors: [{field,message}], traceId}`; không stack trace/secret/PII. 400 JSON/query/header sai (`INVALID_REQUEST`, `INVALID_QUERY`); 401 chưa login (`AUTH_REQUIRED`); 403 sai role hoặc tài khoản bị khóa (`FORBIDDEN`, `ADMIN_REQUIRED`, `ACCOUNT_LOCKED`) hoặc thiếu/sai CSRF (`CSRF_INVALID`); 404 không tồn tại hoặc không thuộc owner, kể cả URI không có route (`NOT_FOUND`); 405 sai phương thức, kèm header `Allow` (`METHOD_NOT_ALLOWED`); 406 khi `Accept` không nhận JSON (không có body); 409 xung đột; 415 body không phải JSON (`UNSUPPORTED_MEDIA_TYPE`); 422 validation nghiệp vụ; 429 quota; 500 lỗi không lường trước (`INTERNAL_ERROR`); 503 dịch vụ phụ thuộc chưa sẵn sàng.
- Các update có version; request body không có userId/role tùy ý để quyết định actor. Backend lấy actor từ Session. Quyền customer áp dụng cả admin đang mua cho chính mình.
- Các mã 401/403 ở trên là hợp đồng khi có identity; bộ khung hiện chỉ denyAll route chưa triển khai. DTO whitelist phải từ chối trường nhạy cảm ngoài quyền ghi, không tự bind entity từ body.
- Cart mutation kiểm tra expectedRevision/cập nhật nguyên tử; sau DELETE 204 frontend đọc lại GET /cart để lấy revision mới. Replay order cũng kiểm tra user ACTIVE/ownership trước tra cứu key; key không thay thế authentication.

## P0 — catalog và identity

| Method / route | Quyền | Dữ liệu / kết quả chính |
|---|---|---|
| GET /products | Public | q tìm theo tên/SKU, categoryId, species, lifeStage, minPrice, maxPrice, page, size. Sort: name,asc (mặc định), name,desc, price,asc, price,desc. Sản phẩm và danh mục phải ACTIVE. |
| GET /products/{id} | Public | Chi tiết, availableStock, metadata đã duyệt; không thấy sản phẩm ẩn |
| GET /categories | Public | Loại ACTIVE |
| GET /auth/csrf | Public | Token/header name cho mutation; lấy lại sau login/logout |
| POST /auth/register | Guest | displayName,email,password; 201 với trạng thái email PENDING, không hash/auto-ADMIN |
| POST /auth/login | Guest | email,password; 200 user summary, giữ giỏ và đổi session ID |
| POST /auth/logout | Đã login | Hủy phiên/giỏ, 204 |
| GET /me | Đã login | Hồ sơ và quyền của chính mình |
| PATCH /me | Đã login | displayName,phone,version; email/role không sửa trong v1 |

## P0 — giỏ và đơn của tôi

| Method / route | Quyền | Nội dung |
|---|---|---|
| GET /cart | Public Session | cartToken, revision, items theo giá hiện hành, subtotal, lỗi availability từng dòng |
| POST /cart/items | Public Session | productId, quantity, expectedRevision; cộng số lượng theo BR10 |
| PATCH /cart/items/{productId} | Public Session | quantity tuyệt đối, expectedRevision |
| DELETE /cart/items/{productId}?expectedRevision=… | Public Session | Xóa dòng, 204; revision stale trả 409 |

| POST /checkout/preview | Customer | cartRevision; báo giá, quoteToken và expiresAt; không giữ hàng |
| POST /orders | Customer | Đã triển khai. Idempotency-Key header + cartToken/cartRevision,quoteToken,recipient,paymentMethod=COD |
| GET /orders | Customer | Đã triển khai. Chỉ đơn của tài khoản hiện tại, `page` và `size`. Sắp xếp theo ngày đặt mới nhất. |
| GET /orders/{id} | Chủ đơn | Đã triển khai. Trả thông tin nhận hàng và các dòng theo snapshot. ID không tồn tại hoặc đơn của người khác trả 404. |
| POST /orders/{id}/cancellation | Chủ đơn | Đã triển khai. Gửi reason và version cùng CSRF. Chỉ hủy PENDING, hoàn tồn và trả id, status, version mới. Đơn của người khác trả 404, version cũ hoặc trạng thái không cho hủy trả 409. |

Khởi tạo phiên bằng GET `/cart` và GET `/auth/csrf` tuần tự trước khi gửi mutation. Gửi token CSRF theo `headerName` trả về. POST/PATCH trả giỏ mới, cùng cấu trúc GET. Mỗi dòng gồm `productId`, `quantity`, `name`, `unitPrice`, `availableStock` và `availabilityError` (null khi mua được). Dòng bị ẩn hoặc xóa vẫn có thể xóa khỏi giỏ, với tên/giá/tồn là null và không tính vào subtotal. Dòng thiếu tồn vẫn có giá hiện hành và được đánh dấu lỗi. Khi nhận `409 CART_CHANGED`, đọc lại giỏ trước khi người dùng xác nhận thao tác tiếp theo.

Preview đã triển khai cho CUSTOMER và ADMIN đang hoạt động. Gửi JSON `{"cartRevision":4}` với CSRF. Response 200 gồm `quoteToken`, `cartToken`, `cartRevision`, `expiresAt`, `items` (productId, sku, name, quantity, unitPrice, lineTotal), `subtotal`, `shippingFee`, `grandTotal` và `paymentMethod` là COD. Tiền là chuỗi VND, phí giao hàng demo bằng 0. Báo giá lưu trong Redis 10 phút và gắn với tài khoản cùng phiên bản giỏ. Revision cũ trả 409; giỏ rỗng, hàng ẩn hoặc thiếu tồn trả 422. Bước tạo đơn phải kiểm tra lại giá và tồn kho.

Ví dụ đặt đơn (không đưa giá/tổng từ client làm nguồn sự thật):

```json
{
  "cartToken": "cart-example",
  "cartRevision": 3,
  "quoteToken": "quote-example",
  "paymentMethod": "COD",
  "recipient": {
    "name": "Khach demo",
    "phone": "0900000000",
    "address": "Dia chi demo, khong phai don giao that"
  }
}
```

Frontend giữ key và body khi mất mạng, retry đúng request. PRICE_CHANGED/QUOTE_EXPIRED/CART_CHANGED yêu cầu preview mới và **ý định mua mới/key mới** sau khách xác nhận. Backend đã commit thì replay cùng key trả order trước khi kiểm tra quote hết hạn/giỏ đã xóa. UI không hiển thị “thanh toán thành công” cho COD chưa thu tiền.

## P0 — admin

Mọi route dưới đây yêu cầu ADMIN ACTIVE.

| Method / route | Nội dung / quy tắc |
|---|---|
| GET /admin/products; GET /admin/products/{id} | Đã triển khai. Lọc `q` (tên/SKU), `categoryId`, `status`, `page`, `size`; gồm cả sản phẩm ẩn, kèm trạng thái danh mục, `contentVersion`, `version`. |
| POST /admin/products; PATCH /admin/products/{id} | Đã triển khai. Trường: categoryId, sku (lưu chữ hoa, duy nhất), name, description, species (DOG/CAT/BOTH), lifeStage (JUNIOR/ADULT/SENIOR/ALL), brand, weightGrams, price (chuỗi VND nguyên > 0), imageUrl, status. POST nhận thêm `initialStock`; PATCH cần `version` và từ chối mọi trường tồn kho. Sửa nội dung tăng `contentVersion`. SKU trùng trả 409 `DUPLICATE_VALUE`. |
| POST /admin/products/{id}/stock-adjustments | Đã triển khai. `delta` nguyên khác 0, `reason`, `version`; tồn âm trả 422 `INVALID_STOCK`. Checkout cũng tăng version sản phẩm nên form cũ trả 409. Ghi `inventory_movement` với người thao tác và lý do. |
| DELETE /admin/products/{id} | Đã triển khai. 204; 409 `PRODUCT_REFERENCED` nếu có trong bất kỳ đơn nào kể cả đơn hủy. Lịch sử tồn giữ `sku_snapshot`. |
| GET /admin/categories; GET /admin/categories/{id} | Đã triển khai. Lọc `q` (tên/slug), `status`; kèm `productCount`. |
| POST /admin/categories; PATCH /admin/categories/{id} | Đã triển khai. name, slug (chữ thường không dấu, số, gạch ngang; duy nhất), status ACTIVE/INACTIVE; PATCH cần `version`. Ẩn danh mục khóa danh mục trước, cùng thứ tự với checkout (AC36). |
| DELETE /admin/categories/{id} | 409 CATEGORY_NOT_EMPTY nếu còn SKU, kể cả ẩn |
| GET /admin/users; GET /admin/users/{id} | Đã triển khai. Lọc `q` (email hoặc tên), `status`, `role`, `page`, `size`; mới tạo trước. Trả id, email, displayName, phone, role, status, createdAt, version, orderCount; không có password/hash. |
| PATCH /admin/users/{id} | Đã triển khai. Chỉ nhận `displayName`, `phone` (null để xóa), `status` (ACTIVE/LOCKED), `version`; trường khác (email, role, password...) trả 422. Không khóa chính mình hoặc admin ACTIVE cuối cùng (409 `ADMIN_PROTECTED`). Tài khoản bị khóa mất quyền từ request kế tiếp. |
| DELETE /admin/users/{id} | Đã triển khai. 204; 409 `USER_HAS_ORDERS` nếu từng đặt đơn kể cả đơn hủy (chỉ được khóa); 409 `ADMIN_PROTECTED` với chính mình/admin cuối cùng. Email chờ gửi của tài khoản bị hủy. |
| GET /admin/orders; GET /admin/orders/{id} | Đã triển khai cho admin ACTIVE. Danh sách hỗ trợ page/size, orderCode, customer (tên hoặc email), status, dateFrom/dateTo (YYYY-MM-DD, bao gồm cả hai ngày theo giờ Việt Nam). Đơn mới nhất đứng trước. Mỗi mục gồm order, customerId, customerName, customerEmail. Chi tiết trả snapshot nhận hàng và dòng đơn. |
| PATCH /admin/orders/{id}/items/{productId} | Đã triển khai. Body `quantity` (nguyên 1–99), `reason`, `version`. Chỉ PENDING/CONFIRMED. Tăng thì trừ thêm tồn (sản phẩm và danh mục phải ACTIVE, đủ tồn); giảm thì hoàn tồn, kể cả khi sản phẩm đã ẩn. Giữ đơn giá snapshot, tính lại tổng, tăng version, ghi lịch sử và biến động tồn. Trả chi tiết đơn. Dòng không thuộc đơn trả 404 `ORDER_ITEM_NOT_FOUND`. |
| POST /admin/orders/{id}/transitions | Đã triển khai. Body `toStatus`, `reason`, `version`, `codReceived`. Chỉ cho PENDING→CONFIRMED/CANCELLED, CONFIRMED→SHIPPING/CANCELLED, SHIPPING→COMPLETED; sai bước trả 409 `INVALID_ORDER_TRANSITION`. Hủy cần lý do và hoàn tồn đúng một lần. COMPLETED cần `codReceived: true`, đặt `paymentStatus` PAID và `paidAt`. Trả chi tiết đơn. |
| GET /admin/notifications; POST /admin/notifications/{id}/retries | Đã triển khai. Lọc `status` (PENDING/SENT/FAILED/CANCELLED), `type`; trả loại, trạng thái, số lần thử, thời điểm, mã đơn và email người nhận đã che (`m***@domain`), không có nội dung mail. Retry chỉ cho FAILED (khác trả 409 `NOTIFICATION_NOT_FAILED`): đưa về PENDING với 3 lần thử mới, trả 202 cùng email đã cập nhật, không tạo lại đơn/user. |

Đề xuất bổ sung điều chỉnh tồn có lý do thay cho ghi đè stock từ form sản phẩm; chỉ đưa vào P0 sau review. Với thao tác sửa đơn, khóa order trước. Các luồng cần kiểm tra cả danh mục và SKU khóa danh mục theo ID tăng dần, rồi SKU theo ID tăng dần. Xem [thứ tự khóa catalog](design/sequences/README.md#khóa-catalog-và-ac36). Version không thay thế transaction.

## P1 — điểm mở rộng

| Route dự kiến | Phạm vi |
|---|---|
| GET/POST /me/pets; GET/PATCH/DELETE /me/pets/{id} | Đã triển khai cho CUSTOMER/ADMIN ACTIVE; chưa đăng nhập trả 401. Trường: `name` (1–60), `species` (DOG/CAT) bắt buộc; tùy chọn `birthDate` (YYYY-MM-DD, không ở tương lai), `estimatedAgeMonths` (0–360), `weightGrams` (1–200000), `preferences` (≤500, null để xóa). PATCH cần `version`; trường lạ như `ownerId` trả 422. Tối đa 20 thú cưng mỗi tài khoản. Hồ sơ của người khác trả 404. Xóa hồ sơ không ảnh hưởng đơn; xóa tài khoản xóa luôn hồ sơ. |
| GET/PUT /consent | Đã triển khai. Public theo Session; khi đăng nhập thì theo tài khoản (lựa chọn của khách vãng lai không tự chuyển sang tài khoản). Body PUT đúng hai trường boolean `analytics`, `personalization`; mặc định cả hai false. Tắt analytics xóa sự kiện và impression đã thu của chủ thể đó, không xóa đơn. |
| POST /search/semantic | Đã triển khai. Public, cần CSRF, tối đa `AI_QUOTA_PER_MINUTE` lần/phút mỗi Session (429 `QUOTA_EXCEEDED`). Body `query` (≤300), tùy chọn `species` (DOG/CAT), `lifeStage` (JUNIOR/ADULT/SENIOR), `maxPrice`, `limit` (1–10). Trả `{mode, items}`: `semantic` dùng vector Gemini, `fallback` dùng từ khóa khi AI tắt/lỗi. Chỉ sản phẩm và danh mục ACTIVE; bộ lọc là điều kiện cứng. |
| POST /assistant/messages | Đã triển khai. Public, cần CSRF, chung quota với tìm kiếm. Body `message` (≤1000), tùy chọn `petId` (chỉ chủ hồ sơ đã đăng nhập, khác trả 404), `species`, `lifeStage`, `maxPrice`. Trả `{answer, needsClarification, products[{id,name,price,availableStock,link,reason}], fallback}`. Model chỉ chọn trong tối đa 8 sản phẩm DB đã lọc; server bỏ sản phẩm ngoài danh sách, giữ tối đa 3, đọc lại giá/tồn. AI lỗi thì trả kết quả từ khóa với `fallback: true`. |
| GET /recommendations | Đã triển khai. `limit` 1–12. Có personalization: theo loài/độ tuổi khách đã xem nhiều nhất 90 ngày, hoặc loài trong hồ sơ thú cưng của chính tài khoản; nếu không thì bán chạy 30 ngày. Chỉ sản phẩm ACTIVE còn hàng. Trả `recommendationId`, `personalized`, mỗi mục có `impressionId`, link và lý do. Impression chỉ lưu khi có analytics. |
| POST /events | Đã triển khai. `{events:[...]}` tối đa 20, mỗi sự kiện có `eventId` UUID và `name` thuộc page_view, product_view, search, add_to_cart, checkout_start, recommendation_click. Không có analytics consent thì không lưu gì (`ignored`). Trùng eventId bị bỏ qua; `order_placed` chỉ backend ghi sau khi đặt đơn thành công. search chỉ lưu bộ lọc chuẩn hóa và số lượng, không lưu câu tìm; page_view chỉ lưu đường dẫn không có query. Click phải trỏ tới impression backend đã cấp cho cùng khách. Trả `{stored, duplicates, rejected, ignored}`. |
| GET /admin/analytics | Đã triển khai. `dateFrom`/`dateTo` (mặc định 30 ngày gần nhất, giờ Việt Nam, tối đa 366 ngày), `includeDemo`. Trả funnel theo phiên đúng thứ tự (xem → giỏ → bắt đầu checkout → đặt đơn), CTR tổng và theo nhóm gợi ý cá nhân hóa/phổ biến, số khách đồng ý, doanh thu chỉ đơn COMPLETED đã thu COD, sản phẩm được xem nhiều, kèm `definitions`. Sự kiện thô và impression được xóa sau 90 ngày. |

Quota, provider, model và schema event chi tiết chốt ở P1. Không mở route AI với quyền thực thi SQL hoặc ghi đơn.

## Mã lỗi cần dùng thống nhất

AUTH_REQUIRED, FORBIDDEN, NOT_FOUND, METHOD_NOT_ALLOWED, UNSUPPORTED_MEDIA_TYPE, INVALID_REQUEST, INTERNAL_ERROR, EMAIL_EXISTS, INVALID_CREDENTIALS, ACCOUNT_LOCKED, CSRF_INVALID, PRODUCT_UNAVAILABLE, INSUFFICIENT_STOCK, INVALID_QUANTITY, CART_CHANGED, PRICE_CHANGED, QUOTE_EXPIRED, IDEMPOTENCY_CONFLICT, VERSION_CONFLICT, INVALID_ORDER_TRANSITION, PRODUCT_REFERENCED, CATEGORY_NOT_EMPTY, USER_HAS_ORDERS, ADMIN_PROTECTED, DEPENDENCY_UNAVAILABLE.

Thông báo login không tiết lộ tài khoản có tồn tại hay không. Error code account locked chỉ trả sau xác minh credentials phù hợp. Luồng bảo mật thực tế phải map lỗi Spring Security vào cùng format khi triển khai.
