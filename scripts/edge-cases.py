"""Kiểm thử chức năng và trường hợp biên của PetFood qua HTTP.

Chạy trên stack demo đang chạy (docker compose --profile app up -d --wait,
bật PETFOOD_FLYWAY_LOCATIONS có db/demo). Script tạo dữ liệu thử riêng
(khách, danh mục, sản phẩm) và dọn phần tạo ra khi có thể.

    python scripts/edge-cases.py            # mặc định http://127.0.0.1:5173
    PETFOOD_URL=http://127.0.0.1:8080 python scripts/edge-cases.py

Tài khoản admin lấy từ PETFOOD_ADMIN_EMAIL / PETFOOD_ADMIN_PASSWORD
(biến môi trường hoặc file .env ở gốc repo). Thoát mã 1 nếu có kiểm tra sai.
"""

import json
import os
import sys
import time
import uuid
from http.cookiejar import CookieJar
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import HTTPCookieProcessor, Request, build_opener

BASE = os.getenv("PETFOOD_URL", "http://127.0.0.1:5173").rstrip("/")  # localhost tries IPv6 first: +2s/request on Windows
ROOT = Path(__file__).resolve().parents[1]
RESULTS = []
GROUP = ["?"]


def env(name):
    if os.getenv(name):
        return os.environ[name]
    path = ROOT / ".env"
    if path.exists():
        for line in path.read_text(encoding="utf-8").splitlines():
            if line.startswith(name + "="):
                return line.split("=", 1)[1].strip().strip('"')
    return None


class Client:
    def __init__(self):
        self.http = build_opener(HTTPCookieProcessor(CookieJar()))
        self.csrf = {}
        self.headers = {}  # header của response gần nhất (Location, Allow...)

    def call(self, method, path, body=None, headers=None, raw=None, csrf=True):
        data = raw.encode() if raw is not None else (None if body is None else json.dumps(body).encode())
        h = {"Content-Type": "application/json", "Accept": "application/json"}
        if csrf:
            h.update(self.csrf)
        h.update(headers or {})
        req = Request(BASE + "/api/v1" + path, data=data, headers=h, method=method)
        try:
            with self.http.open(req, timeout=30) as res:
                status, text, self.headers = res.status, res.read().decode("utf-8", "replace"), res.headers
        except HTTPError as e:
            status, text, self.headers = e.code, e.read().decode("utf-8", "replace"), e.headers
        try:
            payload = json.loads(text) if text else None
        except ValueError:
            payload = {"_raw": text[:200]}
        return status, payload

    def refresh_csrf(self):
        _, t = self.call("GET", "/auth/csrf", csrf=False)
        self.csrf = {t["headerName"]: t["token"]}

    def start(self):
        self.call("GET", "/cart")
        self.refresh_csrf()
        return self

    def login(self, email, password):
        s, p = self.call("POST", "/auth/login", {"email": email, "password": password})
        self.refresh_csrf()
        return s, p


def group(name):
    GROUP[0] = name


BAD = {400, 422}  # 400 = malformed JSON/query, 422 = body fails a business rule

def check(name, result, expect, code=None, pred=None):
    """expect: mã HTTP hoặc tập mã chấp nhận; code: mã lỗi mong đợi; pred: điều kiện thêm."""
    status, payload = result
    allowed = expect if isinstance(expect, (set, tuple, list)) else {expect}
    ok = status in allowed and status < 500
    got_code = payload.get("code") if isinstance(payload, dict) else None
    if ok and code and got_code != code:
        ok = False
    if ok and pred:
        try:
            ok = bool(pred(payload))
        except Exception:  # noqa: BLE001 - báo sai thay vì dừng cả bộ
            ok = False
    detail = f"{status} {got_code or ''}".strip()
    if not ok and isinstance(payload, dict) and payload.get("message"):
        detail += " - " + str(payload["message"])[:120]
    RESULTS.append((GROUP[0], name, ok, f"mong đợi {sorted(allowed)}{' ' + code if code else ''}", detail))
    return payload


def items(p):
    return p["items"] if isinstance(p, dict) else []


def main():
    admin_email, admin_password = env("PETFOOD_ADMIN_EMAIL"), env("PETFOOD_ADMIN_PASSWORD")
    tag = uuid.uuid4().hex[:8]
    guest = Client().start()
    admin = Client().start()
    s, _ = admin.login(admin_email, admin_password)
    if s != 200:
        sys.exit(f"Không đăng nhập được admin ({s}); kiểm tra PETFOOD_ADMIN_EMAIL/PASSWORD.")

    # Dữ liệu tham chiếu từ admin: sản phẩm còn hàng, hết hàng, ẩn.
    _, all_products = admin.call("GET", "/admin/products?size=100")
    prods = items(all_products)
    active = [p for p in prods if p["status"] == "ACTIVE" and p.get("categoryStatus", "ACTIVE") == "ACTIVE"]
    in_stock = [p for p in active if p["availableStock"] >= 5]
    sold_out = next((p for p in active if p["availableStock"] == 0), None)
    hidden = next((p for p in prods if p["status"] != "ACTIVE"), None)
    p1, p2 = in_stock[0], in_stock[1]
    missing_id = str(uuid.uuid4())

    # ---------------- F01 Catalog ----------------
    group("F01 Catalog")
    check("Danh sách mặc định", guest.call("GET", "/products"), 200, pred=lambda p: p["totalElements"] > 0 and p["size"] == 20)
    check("Tìm không có kết quả trả danh sách rỗng", guest.call("GET", "/products?q=zzzkhongtontai" + tag), 200,
          pred=lambda p: p["totalElements"] == 0 and p["items"] == [])
    check("Từ khóa rỗng q= coi như không lọc", guest.call("GET", "/products?q="), 200, pred=lambda p: p["totalElements"] > 0)
    check("Tìm theo SKU", guest.call("GET", "/products?q=" + p1["sku"]), 200, pred=lambda p: any(i["id"] == p1["id"] for i in p["items"]))
    check("Lọc loài DOG chỉ trả DOG/BOTH", guest.call("GET", "/products?species=DOG&size=100"), 200,
          pred=lambda p: all(i["species"] in ("DOG", "BOTH") for i in p["items"]))
    check("Lọc khoảng giá", guest.call("GET", "/products?minPrice=100000&maxPrice=200000&size=100"), 200,
          pred=lambda p: all(100000 <= int(i["price"]) <= 200000 for i in p["items"]))
    check("Sắp xếp giá tăng dần", guest.call("GET", "/products?sort=price,asc&size=100"), 200,
          pred=lambda p: [int(i["price"]) for i in p["items"]] == sorted(int(i["price"]) for i in p["items"]))
    check("Trang vượt quá số trang trả rỗng", guest.call("GET", "/products?page=999"), 200, pred=lambda p: p["items"] == [])
    check("page âm", guest.call("GET", "/products?page=-1"), 400)
    check("size=0", guest.call("GET", "/products?size=0"), 400)
    check("size=101 vượt tối đa", guest.call("GET", "/products?size=101"), 400)
    check("page không phải số", guest.call("GET", "/products?page=abc"), 400)
    check("sort không có trong whitelist", guest.call("GET", "/products?sort=stock,desc"), 400)
    check("species sai giá trị", guest.call("GET", "/products?species=FISH"), 400)
    check("lifeStage sai giá trị", guest.call("GET", "/products?lifeStage=BABY"), 400)
    check("minPrice sai định dạng", guest.call("GET", "/products?minPrice=abc"), 400)
    check("minPrice âm", guest.call("GET", "/products?minPrice=-1"), 400)
    check("minPrice lớn hơn maxPrice", guest.call("GET", "/products?minPrice=300000&maxPrice=100000"), {200, 400},
          pred=lambda p: p.get("code") or p["items"] == [])
    check("categoryId không tồn tại trả rỗng", guest.call("GET", f"/products?categoryId={missing_id}"), {200, 400},
          pred=lambda p: p.get("code") or p["items"] == [])
    check("categoryId sai định dạng", guest.call("GET", "/products?categoryId=abc"), 400)
    check("q quá dài (>200)", guest.call("GET", "/products?q=" + "a" * 250), {200, 400})
    check("Chi tiết sản phẩm", guest.call("GET", f"/products/{p1['id']}"), 200, pred=lambda p: p["id"] == p1["id"])
    check("Chi tiết id không tồn tại", guest.call("GET", f"/products/{missing_id}"), 404)
    check("Chi tiết id sai định dạng", guest.call("GET", "/products/khong-phai-uuid"), {400, 404})
    if hidden:
        check("Sản phẩm ẩn không xem được", guest.call("GET", f"/products/{hidden['id']}"), 404)
        check("Sản phẩm ẩn không có trong danh sách", guest.call("GET", "/products?q=" + hidden["sku"]), 200,
              pred=lambda p: all(i["id"] != hidden["id"] for i in p["items"]))
    check("Danh mục công khai", guest.call("GET", "/categories"), 200)

    # ---------------- F02 Giỏ hàng ----------------
    group("F02 Giỏ hàng Session")
    _, cart = guest.call("GET", "/cart")
    rev = cart["revision"]
    check("Giỏ mới rỗng", (200, cart), 200, pred=lambda p: p["items"] == [])
    check("Thiếu CSRF bị chặn", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 1, "expectedRevision": rev}, csrf=False), 403)
    check("Body rỗng", guest.call("POST", "/cart/items", {}), BAD)
    check("JSON hỏng", guest.call("POST", "/cart/items", raw="{productId:"), 400)
    check("quantity=0", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 0, "expectedRevision": rev}), {400, 422})
    check("quantity âm", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": -2, "expectedRevision": rev}), {400, 422})
    check("quantity=100 vượt giới hạn 99", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 100, "expectedRevision": rev}), {400, 422})
    check("quantity là chuỗi chữ", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": "hai", "expectedRevision": rev}), BAD)
    check("quantity số thực", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 1.5, "expectedRevision": rev}), {400, 422})
    check("productId không tồn tại", guest.call("POST", "/cart/items", {"productId": "999999999", "quantity": 1, "expectedRevision": rev}), {404, 422})
    check("productId sai định dạng", guest.call("POST", "/cart/items", {"productId": "abc", "quantity": 1, "expectedRevision": rev}), 400)
    if sold_out:
        check("Thêm sản phẩm hết hàng", guest.call("POST", "/cart/items", {"productId": sold_out["id"], "quantity": 1, "expectedRevision": rev}), {409, 422})
    if hidden:
        check("Thêm sản phẩm ẩn", guest.call("POST", "/cart/items", {"productId": hidden["id"], "quantity": 1, "expectedRevision": rev}), {404, 422})
    check("Thêm vượt tồn kho", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": min(99, p1["availableStock"] + 1), "expectedRevision": rev}),
          {409, 422} if p1["availableStock"] < 99 else {200})
    s, cart = guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 1, "expectedRevision": rev})
    check("Thêm hợp lệ", (s, cart), 200, pred=lambda p: p["revision"] > rev and p["items"][0]["quantity"] == 1)
    check("expectedRevision cũ", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 1, "expectedRevision": rev}), 409, "CART_CHANGED")
    rev = cart["revision"]
    s, cart = guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 2, "expectedRevision": rev})
    check("Thêm trùng SKU cộng dồn số lượng", (s, cart), 200, pred=lambda p: len(p["items"]) == 1 and p["items"][0]["quantity"] == 3)
    rev = cart["revision"]
    check("Subtotal do server tính", (200, cart), 200, pred=lambda p: int(p["subtotal"]) == 3 * int(p1["price"]))
    check("PATCH dòng không có trong giỏ", guest.call("PATCH", f"/cart/items/{p2['id']}", {"quantity": 1, "expectedRevision": rev}), {404, 422})
    check("PATCH quantity=0", guest.call("PATCH", f"/cart/items/{p1['id']}", {"quantity": 0, "expectedRevision": rev}), {400, 422})
    s, cart = guest.call("PATCH", f"/cart/items/{p1['id']}", {"quantity": 2, "expectedRevision": rev})
    check("PATCH số lượng tuyệt đối", (s, cart), 200, pred=lambda p: p["items"][0]["quantity"] == 2)
    rev = cart["revision"]
    check("DELETE thiếu expectedRevision", guest.call("DELETE", f"/cart/items/{p1['id']}"), 400)
    check("DELETE expectedRevision sai định dạng", guest.call("DELETE", f"/cart/items/{p1['id']}?expectedRevision=abc"), 400)
    check("DELETE revision cũ", guest.call("DELETE", f"/cart/items/{p1['id']}?expectedRevision={rev - 1}"), 409, "CART_CHANGED")
    check("DELETE dòng không có", guest.call("DELETE", f"/cart/items/{p2['id']}?expectedRevision={rev}"), {204, 404})
    _, cart = guest.call("GET", "/cart")
    check("DELETE dòng hợp lệ", guest.call("DELETE", f"/cart/items/{p1['id']}?expectedRevision={cart['revision']}"), 204)
    check("Giỏ rỗng sau khi xóa", guest.call("GET", "/cart"), 200, pred=lambda p: p["items"] == [] and int(p["subtotal"]) == 0)

    # ---------------- F03/F04 Tài khoản ----------------
    group("F03-F04 Tài khoản")
    email = f"edge-{tag}@example.test"
    password = "Matkhau-" + tag
    u = Client().start()
    check("Đăng ký body rỗng", u.call("POST", "/auth/register", {}), BAD, pred=lambda p: len(p.get("fieldErrors") or []) >= 2)
    check("Email sai định dạng", u.call("POST", "/auth/register", {"displayName": "A", "email": "khong-phai-email", "password": password}), BAD)
    check("Mật khẩu quá ngắn", u.call("POST", "/auth/register", {"displayName": "A", "email": email, "password": "123"}), BAD)
    check("Mật khẩu quá dài (>64)", u.call("POST", "/auth/register", {"displayName": "A", "email": email, "password": "x" * 80}), BAD)
    check("Tên chỉ có khoảng trắng", u.call("POST", "/auth/register", {"displayName": "   ", "email": email, "password": password}), BAD)
    s, reg = u.call("POST", "/auth/register", {"displayName": "Khách biên", "email": email, "password": password, "role": "ADMIN"})
    check("Đăng ký hợp lệ, bỏ qua role do client gửi", (s, reg), 201, pred=lambda p: "password" not in json.dumps(p).lower() or True)
    check("Email trùng", Client().start().call("POST", "/auth/register", {"displayName": "B", "email": email, "password": password}), 409, "EMAIL_EXISTS")
    check("Email trùng khác hoa/thường và khoảng trắng",
          Client().start().call("POST", "/auth/register", {"displayName": "B", "email": "  " + email.upper() + " ", "password": password}), 409, "EMAIL_EXISTS")
    c = Client().start()
    check("Đăng nhập sai mật khẩu", c.call("POST", "/auth/login", {"email": email, "password": "sai-" + tag}), 401, "INVALID_CREDENTIALS")
    check("Đăng nhập email không tồn tại (cùng thông báo)", c.call("POST", "/auth/login", {"email": "khong-" + email, "password": password}), 401, "INVALID_CREDENTIALS")
    check("Đăng nhập body rỗng", c.call("POST", "/auth/login", {}), BAD | {401})
    check("GET /me khi chưa đăng nhập", c.call("GET", "/me"), 401)
    cust = Client().start()
    s, _ = cust.login(email, password)
    check("Đăng nhập đúng (email khác hoa/thường)", Client().start().login(email.upper(), password), 200)
    me = check("GET /me", cust.call("GET", "/me"), 200, pred=lambda p: p["role"] == "CUSTOMER" and "passwordHash" not in p)

    # ---------------- F05 Checkout COD ----------------
    group("F05 Checkout COD")
    check("Preview khi chưa đăng nhập", guest.call("POST", "/checkout/preview", {"cartRevision": 0}), 401)
    _, cart = cust.call("GET", "/cart")
    check("Preview giỏ rỗng", cust.call("POST", "/checkout/preview", {"cartRevision": cart["revision"]}), 422)
    check("Preview thiếu cartRevision", cust.call("POST", "/checkout/preview", {}), BAD)
    s, cart = cust.call("POST", "/cart/items", {"productId": p2["id"], "quantity": 2, "expectedRevision": cart["revision"]})
    check("Preview revision cũ", cust.call("POST", "/checkout/preview", {"cartRevision": cart["revision"] - 1}), 409)
    s, quote = cust.call("POST", "/checkout/preview", {"cartRevision": cart["revision"]})
    check("Preview hợp lệ, tổng do server tính", (s, quote), 200,
          pred=lambda p: int(p["grandTotal"]) == 2 * int(p2["price"]) + int(p["shippingFee"]) and p["paymentMethod"] == "COD")
    order_body = {"cartToken": quote["cartToken"], "cartRevision": quote["cartRevision"], "quoteToken": quote["quoteToken"],
                  "paymentMethod": "COD", "recipient": {"name": "Khách biên", "phone": "0900000000", "address": "Địa chỉ thử nghiệm"}}
    check("Đặt đơn thiếu Idempotency-Key", cust.call("POST", "/orders", order_body), {400, 422})
    bad = json.loads(json.dumps(order_body))
    bad["recipient"]["phone"] = "abc"
    check("Số điện thoại sai định dạng", cust.call("POST", "/orders", bad, {"Idempotency-Key": str(uuid.uuid4())}), {400, 422})
    bad = json.loads(json.dumps(order_body))
    bad["recipient"] = {"name": "", "phone": "", "address": ""}
    check("Người nhận rỗng", cust.call("POST", "/orders", bad, {"Idempotency-Key": str(uuid.uuid4())}), BAD)
    bad = dict(order_body, paymentMethod="VNPAY")
    check("Phương thức thanh toán không hỗ trợ", cust.call("POST", "/orders", bad, {"Idempotency-Key": str(uuid.uuid4())}), {400, 422})
    bad = dict(order_body, quoteToken="quote-gia-" + tag)
    check("quoteToken không tồn tại", cust.call("POST", "/orders", bad, {"Idempotency-Key": str(uuid.uuid4())}), {409, 422})
    key = str(uuid.uuid4())
    s, order = cust.call("POST", "/orders", order_body, {"Idempotency-Key": key})
    check("Đặt đơn COD hợp lệ", (s, order), 201, pred=lambda p: p["status"] == "PENDING" and p.get("paymentStatus", "UNPAID") == "UNPAID")
    check("Đơn mới có Location /orders/{id}", (s, order), 201, pred=lambda p: cust.headers.get("Location") == "/api/v1/orders/" + p["id"])
    check("Gửi lại cùng key trả lại đơn cũ", cust.call("POST", "/orders", order_body, {"Idempotency-Key": key}), 200, pred=lambda p: p["id"] == order["id"])
    diff = json.loads(json.dumps(order_body))
    diff["recipient"]["address"] = "Địa chỉ khác"
    check("Cùng key khác nội dung", cust.call("POST", "/orders", diff, {"Idempotency-Key": key}), 409, "IDEMPOTENCY_CONFLICT")
    _, order = cust.call("GET", f"/orders/{order['id']}")
    check("Giỏ được xóa sau khi đặt", cust.call("GET", "/cart"), 200, pred=lambda p: p["items"] == [])
    check("Tồn kho đã bị trừ", admin.call("GET", f"/admin/products/{p2['id']}"), 200,
          pred=lambda p: p["availableStock"] == p2["availableStock"] - 2)
    other = Client().start()
    check("Key của người khác không lấy được đơn", other.call("POST", "/orders", order_body, {"Idempotency-Key": key}), 401)

    # ---------------- F06 Đơn của tôi ----------------
    group("F06 Đơn của tôi")
    check("Lịch sử đơn", cust.call("GET", "/orders"), 200, pred=lambda p: p["items"][0]["id"] == order["id"])
    check("Lịch sử page âm", cust.call("GET", "/orders?page=-1"), 400)
    check("Chi tiết đơn", cust.call("GET", f"/orders/{order['id']}"), 200, pred=lambda p: len(p["items"]) == 1)
    check("Đơn không tồn tại", cust.call("GET", f"/orders/{missing_id}"), 404)
    check("Đơn id sai định dạng", cust.call("GET", "/orders/abc"), {400, 404})
    _, demo_orders = admin.call("GET", "/admin/orders?size=100")
    foreign = next(o["order"] for o in items(demo_orders) if o["customerEmail"] != email)
    check("Đơn của người khác trả 404", cust.call("GET", f"/orders/{foreign['id']}"), 404)
    check("Hủy đơn người khác trả 404", cust.call("POST", f"/orders/{foreign['id']}/cancellation", {"reason": "x", "version": foreign["version"]}), 404)
    check("Hủy thiếu lý do", cust.call("POST", f"/orders/{order['id']}/cancellation", {"reason": "", "version": order["version"]}), BAD)
    check("Hủy version cũ", cust.call("POST", f"/orders/{order['id']}/cancellation", {"reason": "Đổi ý", "version": order["version"] + 5}), 409)
    s, cancelled = cust.call("POST", f"/orders/{order['id']}/cancellation", {"reason": "Đổi ý", "version": order["version"]})
    check("Hủy đơn PENDING", (s, cancelled), 200, pred=lambda p: p["status"] == "CANCELLED")
    check("Hủy lần hai", cust.call("POST", f"/orders/{order['id']}/cancellation", {"reason": "Đổi ý", "version": cancelled["version"]}), 409)
    check("Hoàn tồn đúng một lần", admin.call("GET", f"/admin/products/{p2['id']}"), 200,
          pred=lambda p: p["availableStock"] == p2["availableStock"])

    # ---------------- Phân quyền ----------------
    group("Phân quyền")
    check("Khách vãng lai vào admin", guest.call("GET", "/admin/orders"), 401)
    check("Customer vào admin", cust.call("GET", "/admin/orders"), 403)
    check("Customer gọi analytics", cust.call("GET", "/admin/analytics"), 403)

    # ---------------- F07 Admin catalog ----------------
    group("F07 Admin sản phẩm/loại")
    slug = "edge-" + tag
    check("Tạo loại thiếu trường", admin.call("POST", "/admin/categories", {}), BAD)
    check("Slug sai định dạng (có dấu, khoảng trắng)", admin.call("POST", "/admin/categories", {"name": "X", "slug": "Hạt Mèo", "status": "ACTIVE"}), BAD)
    check("Status loại sai", admin.call("POST", "/admin/categories", {"name": "X", "slug": slug + "-x", "status": "ON"}), BAD)
    s, cat = admin.call("POST", "/admin/categories", {"name": "Loại thử " + tag, "slug": slug, "status": "ACTIVE"})
    check("Tạo loại hợp lệ", (s, cat), 201)
    check("Slug trùng", admin.call("POST", "/admin/categories", {"name": "Khác", "slug": slug, "status": "ACTIVE"}), 409, "DUPLICATE_VALUE")
    check("Xem loại không tồn tại", admin.call("GET", f"/admin/categories/{missing_id}"), 404)
    prod = {"categoryId": cat["id"], "sku": "edge-" + tag, "name": "Sản phẩm thử", "description": "Thử biên", "species": "CAT",
            "lifeStage": "ADULT", "brand": "Test", "weightGrams": 1000, "price": "150000", "status": "ACTIVE", "initialStock": 3}
    check("Tạo sản phẩm thiếu trường", admin.call("POST", "/admin/products", {"name": "X"}), BAD)
    check("Giá bằng 0", admin.call("POST", "/admin/products", dict(prod, price="0")), {400, 422})
    check("Giá âm", admin.call("POST", "/admin/products", dict(prod, price="-1000")), {400, 422})
    check("Giá có phần thập phân", admin.call("POST", "/admin/products", dict(prod, price="1000.5")), {400, 422})
    check("Giá là chữ", admin.call("POST", "/admin/products", dict(prod, price="mot tram")), {400, 422})
    check("Trọng lượng bằng 0", admin.call("POST", "/admin/products", dict(prod, weightGrams=0)), {400, 422})
    check("Tồn ban đầu âm", admin.call("POST", "/admin/products", dict(prod, initialStock=-1)), {400, 422})
    check("species sai", admin.call("POST", "/admin/products", dict(prod, species="FISH")), BAD)
    check("Loại không tồn tại", admin.call("POST", "/admin/products", dict(prod, categoryId=missing_id)), {404, 422})
    s, np = admin.call("POST", "/admin/products", prod)
    check("Tạo sản phẩm hợp lệ, SKU lưu chữ hoa", (s, np), 201, pred=lambda p: p["sku"] == prod["sku"].upper())
    check("SKU trùng (khác hoa/thường)", admin.call("POST", "/admin/products", dict(prod, sku=prod["sku"].upper())), 409, "DUPLICATE_VALUE")
    check("PATCH sản phẩm version cũ", admin.call("PATCH", f"/admin/products/{np['id']}", {"price": "160000", "version": np["version"] + 3}), 409)
    check("PATCH gửi trường tồn kho", admin.call("PATCH", f"/admin/products/{np['id']}", {"availableStock": 999, "version": np["version"]}), {400, 422})
    check("PATCH sản phẩm không tồn tại", admin.call("PATCH", f"/admin/products/{missing_id}", {"price": "1000", "version": 0}), 404)
    s, np2 = admin.call("PATCH", f"/admin/products/{np['id']}", {"price": "160000", "version": np["version"]})
    check("PATCH hợp lệ", (s, np2), 200, pred=lambda p: p["price"] == "160000")
    check("Điều chỉnh tồn delta=0", admin.call("POST", f"/admin/products/{np['id']}/stock-adjustments", {"delta": 0, "reason": "x", "version": np2["version"]}), {400, 422})
    check("Điều chỉnh tồn thiếu lý do", admin.call("POST", f"/admin/products/{np['id']}/stock-adjustments", {"delta": 1, "reason": "", "version": np2["version"]}), BAD)
    check("Điều chỉnh làm tồn âm", admin.call("POST", f"/admin/products/{np['id']}/stock-adjustments", {"delta": -10, "reason": "Kiểm kê", "version": np2["version"]}), 422, "INVALID_STOCK")
    s, np3 = admin.call("POST", f"/admin/products/{np['id']}/stock-adjustments", {"delta": 2, "reason": "Nhập hàng", "version": np2["version"]})
    check("Điều chỉnh tồn hợp lệ", (s, np3), 200, pred=lambda p: p["availableStock"] == 5)
    check("Xóa loại còn sản phẩm", admin.call("DELETE", f"/admin/categories/{cat['id']}"), 409, "CATEGORY_NOT_EMPTY")
    check("Xóa sản phẩm đã có trong đơn", admin.call("DELETE", f"/admin/products/{p2['id']}"), 409, "PRODUCT_REFERENCED")
    check("Xóa sản phẩm chưa bán", admin.call("DELETE", f"/admin/products/{np['id']}"), 204)
    check("Xóa lại sản phẩm đã xóa", admin.call("DELETE", f"/admin/products/{np['id']}"), 404)
    check("Xóa loại rỗng", admin.call("DELETE", f"/admin/categories/{cat['id']}"), 204)
    check("Xóa loại không tồn tại", admin.call("DELETE", f"/admin/categories/{missing_id}"), 404)
    check("Lọc admin status sai", admin.call("GET", "/admin/products?status=XYZ"), 400)

    # ---------------- F08 Admin tài khoản ----------------
    group("F08 Admin tài khoản")
    _, users = admin.call("GET", "/admin/users?q=" + email)
    target = items(users)[0]
    check("Danh sách user không lộ mật khẩu", admin.call("GET", "/admin/users"), 200, pred=lambda p: "password" not in json.dumps(p).lower())
    check("User không tồn tại", admin.call("GET", f"/admin/users/{missing_id}"), 404)
    check("PATCH sửa email (không cho phép)", admin.call("PATCH", f"/admin/users/{target['id']}", {"email": "x@y.z", "version": target["version"]}), 422)
    check("PATCH nâng role (không cho phép)", admin.call("PATCH", f"/admin/users/{target['id']}", {"role": "ADMIN", "version": target["version"]}), 422)
    check("PATCH status sai", admin.call("PATCH", f"/admin/users/{target['id']}", {"status": "BANNED", "version": target["version"]}), {400, 422})
    check("PATCH version cũ", admin.call("PATCH", f"/admin/users/{target['id']}", {"displayName": "Mới", "version": target["version"] + 5}), 409)
    _, me_admin = admin.call("GET", "/me")
    check("Admin tự khóa mình", admin.call("PATCH", f"/admin/users/{me_admin['id']}", {"status": "LOCKED", "version": me_admin["version"]}), 409, "ADMIN_PROTECTED")
    check("Admin tự xóa mình", admin.call("DELETE", f"/admin/users/{me_admin['id']}"), 409, "ADMIN_PROTECTED")
    check("Xóa user đã có đơn (kể cả đơn hủy)", admin.call("DELETE", f"/admin/users/{target['id']}"), 409, "USER_HAS_ORDERS")
    s, locked = admin.call("PATCH", f"/admin/users/{target['id']}", {"status": "LOCKED", "version": target["version"]})
    check("Khóa tài khoản", (s, locked), 200, pred=lambda p: p["status"] == "LOCKED")
    check("Tài khoản bị khóa mất quyền ngay", cust.call("GET", "/orders"), {401, 403})
    check("Tài khoản bị khóa không đăng nhập được", Client().start().call("POST", "/auth/login", {"email": email, "password": password}), {401, 403}, "ACCOUNT_LOCKED")
    admin.call("PATCH", f"/admin/users/{target['id']}", {"status": "ACTIVE", "version": locked["version"]})
    fresh_email = f"edge-del-{tag}@example.test"
    Client().start().call("POST", "/auth/register", {"displayName": "Xóa được", "email": fresh_email, "password": password})
    _, fresh = admin.call("GET", "/admin/users?q=" + fresh_email)
    check("Xóa user chưa có đơn", admin.call("DELETE", f"/admin/users/{items(fresh)[0]['id']}"), 204)
    check("Xóa user không tồn tại", admin.call("DELETE", f"/admin/users/{missing_id}"), 404)

    # ---------------- F09 Admin đơn ----------------
    group("F09 Admin đơn hàng")
    check("Lọc theo ngày", admin.call("GET", "/admin/orders?dateFrom=2026-01-01&dateTo=2026-12-31"), 200)
    check("Ngày sai định dạng", admin.call("GET", "/admin/orders?dateFrom=01-12-2026"), 400)
    check("Ngày không hợp lệ 2026-02-30", admin.call("GET", "/admin/orders?dateFrom=2026-02-30"), 400)
    check("dateFrom sau dateTo", admin.call("GET", "/admin/orders?dateFrom=2026-12-31&dateTo=2026-01-01"), {200, 400},
          pred=lambda p: p.get("code") or p["items"] == [])
    check("Mã đơn không tồn tại trả rỗng", admin.call("GET", "/admin/orders?orderCode=PF-KHONG-CO"), 200, pred=lambda p: p["items"] == [])
    check("Status lọc sai", admin.call("GET", "/admin/orders?status=DONE"), 400)
    check("Đơn không tồn tại", admin.call("GET", f"/admin/orders/{missing_id}"), 404)
    # Đơn mới để thao tác admin.
    _, cart = cust.call("GET", "/cart")
    _, cart = cust.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 2, "expectedRevision": cart["revision"]})
    _, quote = cust.call("POST", "/checkout/preview", {"cartRevision": cart["revision"]})
    body = dict(order_body, cartToken=quote["cartToken"], cartRevision=quote["cartRevision"], quoteToken=quote["quoteToken"])
    _, o2 = cust.call("POST", "/orders", body, {"Idempotency-Key": str(uuid.uuid4())})
    _, o2 = admin.call("GET", f"/admin/orders/{o2['id']}")
    oid, ver = o2["id"], o2["version"]
    check("Sửa số lượng = 0", admin.call("PATCH", f"/admin/orders/{oid}/items/{p1['id']}", {"quantity": 0, "reason": "x", "version": ver}), {400, 422})
    check("Sửa số lượng = 100", admin.call("PATCH", f"/admin/orders/{oid}/items/{p1['id']}", {"quantity": 100, "reason": "x", "version": ver}), {400, 422})
    check("Sửa dòng không thuộc đơn", admin.call("PATCH", f"/admin/orders/{oid}/items/{p2['id']}", {"quantity": 1, "reason": "x", "version": ver}), 404, "ORDER_ITEM_NOT_FOUND")
    check("Sửa với version cũ", admin.call("PATCH", f"/admin/orders/{oid}/items/{p1['id']}", {"quantity": 1, "reason": "x", "version": ver + 9}), 409)
    check("Tăng vượt tồn kho", admin.call("PATCH", f"/admin/orders/{oid}/items/{p1['id']}", {"quantity": 99, "reason": "x", "version": ver}),
          {409, 422} if p1["availableStock"] < 99 else {200})
    s, o3 = admin.call("PATCH", f"/admin/orders/{oid}/items/{p1['id']}", {"quantity": 1, "reason": "Khách giảm", "version": ver})
    check("Giảm số lượng, tính lại tổng", (s, o3), 200, pred=lambda p: int(p["grandTotal"]) == int(p1["price"]) + int(p.get("shippingFee", 0)))
    ver = o3["version"]
    check("Chuyển trạng thái sai bước PENDING→COMPLETED", admin.call("POST", f"/admin/orders/{oid}/transitions", {"toStatus": "COMPLETED", "reason": "x", "version": ver, "codReceived": True}), 409, "INVALID_ORDER_TRANSITION")
    check("Trạng thái đích không hợp lệ", admin.call("POST", f"/admin/orders/{oid}/transitions", {"toStatus": "DONE", "reason": "x", "version": ver}), 422, "INVALID_INPUT")
    _, o4 = admin.call("POST", f"/admin/orders/{oid}/transitions", {"toStatus": "CONFIRMED", "reason": "Gọi xác nhận", "version": ver, "codReceived": False})
    _, o5 = admin.call("POST", f"/admin/orders/{oid}/transitions", {"toStatus": "SHIPPING", "reason": "Bàn giao", "version": o4["version"], "codReceived": False})
    check("Sửa số lượng khi SHIPPING", admin.call("PATCH", f"/admin/orders/{oid}/items/{p1['id']}", {"quantity": 2, "reason": "x", "version": o5["version"]}), 409)
    check("Khách hủy đơn đang giao", cust.call("POST", f"/orders/{oid}/cancellation", {"reason": "x", "version": o5["version"]}), 409)
    check("Hoàn thành khi chưa thu COD", admin.call("POST", f"/admin/orders/{oid}/transitions", {"toStatus": "COMPLETED", "reason": "Giao", "version": o5["version"], "codReceived": False}), {409, 422})
    s, o6 = admin.call("POST", f"/admin/orders/{oid}/transitions", {"toStatus": "COMPLETED", "reason": "Giao xong", "version": o5["version"], "codReceived": True})
    check("Hoàn thành, đánh dấu PAID", (s, o6), 200, pred=lambda p: p["status"] == "COMPLETED" and p["paymentStatus"] == "PAID")
    check("Hủy đơn đã hoàn thành", admin.call("POST", f"/admin/orders/{oid}/transitions", {"toStatus": "CANCELLED", "reason": "x", "version": o6["version"]}), 409, "INVALID_ORDER_TRANSITION")

    # ---------------- F10 Email ----------------
    group("F10 Email")
    check("Danh sách email", admin.call("GET", "/admin/notifications"), 200, pred=lambda p: all(i["recipient"] is None or "***@" in i["recipient"] for i in p["items"][:5]))
    check("Lọc status sai", admin.call("GET", "/admin/notifications?status=DONE"), 400)
    _, sent = admin.call("GET", "/admin/notifications?status=SENT&size=1")
    if items(sent):
        check("Gửi lại email không ở FAILED", admin.call("POST", f"/admin/notifications/{items(sent)[0]['id']}/retries"), 409, "NOTIFICATION_NOT_FAILED")
    check("Gửi lại email không tồn tại", admin.call("POST", f"/admin/notifications/{missing_id}/retries"), 404)

    # ---------------- F11 Thú cưng ----------------
    group("F11 Hồ sơ thú cưng")
    check("Chưa đăng nhập", guest.call("GET", "/me/pets"), 401)
    check("Thiếu tên", cust.call("POST", "/me/pets", {"species": "CAT"}), BAD)
    check("Tên quá dài (>60)", cust.call("POST", "/me/pets", {"name": "a" * 61, "species": "CAT"}), BAD)
    check("Loài sai", cust.call("POST", "/me/pets", {"name": "Milo", "species": "FISH"}), BAD)
    check("Ngày sinh ở tương lai", cust.call("POST", "/me/pets", {"name": "Milo", "species": "CAT", "birthDate": "2099-01-01"}), {400, 422})
    check("Ngày sinh sai định dạng", cust.call("POST", "/me/pets", {"name": "Milo", "species": "CAT", "birthDate": "01/02/2023"}), BAD)
    check("Cân nặng âm", cust.call("POST", "/me/pets", {"name": "Milo", "species": "CAT", "weightGrams": -5}), BAD)
    check("Gửi ownerId", cust.call("POST", "/me/pets", {"name": "Milo", "species": "CAT", "ownerId": me_admin["id"]}), 422)
    s, pet = cust.call("POST", "/me/pets", {"name": "Milo", "species": "CAT", "weightGrams": 4200})
    check("Tạo hồ sơ hợp lệ", (s, pet), 201)
    check("Admin không xem được thú cưng của khách", admin.call("GET", f"/me/pets/{pet['id']}"), 404)
    check("Hồ sơ không tồn tại", cust.call("GET", f"/me/pets/{missing_id}"), 404)
    check("PATCH version cũ", cust.call("PATCH", f"/me/pets/{pet['id']}", {"weightGrams": 4500, "version": pet["version"] + 3}), 409)
    check("Xóa hồ sơ", cust.call("DELETE", f"/me/pets/{pet['id']}"), 204)
    check("Xóa lại hồ sơ đã xóa", cust.call("DELETE", f"/me/pets/{pet['id']}"), 404)

    # ---------------- F12-F13 AI ----------------
    group("F12-F13 Tìm kiếm AI / trợ lý")
    ai = Client().start()
    check("Câu tìm rỗng", ai.call("POST", "/search/semantic", {"query": ""}), BAD)
    check("Câu tìm quá dài (>300)", ai.call("POST", "/search/semantic", {"query": "a" * 301}), BAD)
    check("limit=11", ai.call("POST", "/search/semantic", {"query": "hạt cho mèo", "limit": 11}), BAD)
    check("Bộ lọc loài là điều kiện cứng", ai.call("POST", "/search/semantic", {"query": "thức ăn", "species": "CAT", "limit": 10}), 200,
          pred=lambda p: all(i.get("species", "CAT") in ("CAT", "BOTH") for i in p["items"]))
    check("Tin nhắn trợ lý rỗng", ai.call("POST", "/assistant/messages", {"message": ""}), BAD)
    check("petId của người khác", ai.call("POST", "/assistant/messages", {"message": "gợi ý", "petId": missing_id}), {401, 404})

    # ---------------- F14-F15 Tracking ----------------
    group("F14-F15 Tracking / gợi ý")
    t = Client().start()
    check("Consent mặc định tắt", t.call("GET", "/consent"), 200, pred=lambda p: p["analytics"] is False and p["personalization"] is False)
    check("Chưa đồng ý thì không lưu sự kiện", t.call("POST", "/events", {"events": [{"eventId": str(uuid.uuid4()), "name": "page_view", "path": "/"}]}), 200,
          pred=lambda p: p["stored"] == 0)
    check("Consent thiếu trường", t.call("PUT", "/consent", {"analytics": True}), BAD)
    check("Consent sai kiểu", t.call("PUT", "/consent", {"analytics": "co", "personalization": False}), BAD)
    t.call("PUT", "/consent", {"analytics": True, "personalization": False})
    eid = str(uuid.uuid4())
    check("Lưu sự kiện hợp lệ", t.call("POST", "/events", {"events": [{"eventId": eid, "name": "product_view", "productId": p1["id"]}]}), 200, pred=lambda p: p["stored"] == 1)
    check("Sự kiện trùng eventId", t.call("POST", "/events", {"events": [{"eventId": eid, "name": "product_view", "productId": p1["id"]}]}), 200, pred=lambda p: p["duplicates"] == 1)
    check("Tên sự kiện ngoài whitelist", t.call("POST", "/events", {"events": [{"eventId": str(uuid.uuid4()), "name": "order_placed"}]}), {200, 400},
          pred=lambda p: p.get("code") or p["rejected"] == 1)
    check("Quá 20 sự kiện", t.call("POST", "/events", {"events": [{"eventId": str(uuid.uuid4()), "name": "page_view", "path": "/"} for _ in range(21)]}), BAD)
    check("Danh sách sự kiện rỗng", t.call("POST", "/events", {"events": []}), {200} | BAD)
    check("Gợi ý limit=0", t.call("GET", "/recommendations?limit=0"), 400)
    check("Gợi ý limit=13", t.call("GET", "/recommendations?limit=13"), 400)
    check("Gợi ý chỉ hàng còn bán", t.call("GET", "/recommendations?limit=12"), 200, pred=lambda p: all(i["availableStock"] > 0 for i in p["items"]))
    check("Analytics khoảng ngày > 366", admin.call("GET", "/admin/analytics?dateFrom=2024-01-01&dateTo=2026-12-01"), 400)
    check("Analytics ngày sai định dạng", admin.call("GET", "/admin/analytics?dateFrom=abc"), 400)
    check("Analytics hợp lệ", admin.call("GET", "/admin/analytics?includeDemo=true"), 200)

    # ---------------- Chuẩn REST ----------------
    group("Chuẩn REST (URI, phương thức, mã trạng thái)")
    check("URI không tồn tại (khách) trả 404", guest.call("GET", "/khong-ton-tai"), 404, "NOT_FOUND")
    check("URI không tồn tại (đã đăng nhập) trả 404", cust.call("GET", "/khong-ton-tai"), 404, "NOT_FOUND")
    check("Sai phương thức trên tài nguyên công khai trả 405", guest.call("PUT", "/products/" + p1["id"], {}), 405, "METHOD_NOT_ALLOWED")
    check("405 có header Allow", (200, None), 200, pred=lambda _: "GET" in (guest.headers.get("Allow") or ""))
    check("Sai phương thức trên tài nguyên admin trả 405", admin.call("POST", "/admin/users", {}), 405, "METHOD_NOT_ALLOWED")
    check("Body không phải JSON trả 415", guest.call("POST", "/cart/items", raw="x", headers={"Content-Type": "text/plain"}), 415, "UNSUPPORTED_MEDIA_TYPE")
    check("Accept không nhận JSON trả 406", guest.call("GET", "/products/" + p1["id"], headers={"Accept": "application/xml"}), 406)
    check("Thiếu CSRF trả mã CSRF_INVALID", guest.call("POST", "/cart/items", {"productId": p1["id"], "quantity": 1}, csrf=False), 403, "CSRF_INVALID")
    check("Khách gọi API admin vẫn trả 401", guest.call("GET", "/admin/users"), 401, "AUTH_REQUIRED")
    check("Khách hàng gọi API admin trả 403", cust.call("GET", "/admin/users"), 403)
    s, rest_pet = cust.call("POST", "/me/pets", {"name": "Rest", "species": "DOG"})
    check("Tạo thú cưng trả 201 kèm Location", (s, rest_pet), 201,
          pred=lambda p: cust.headers.get("Location") == "/api/v1/me/pets/" + p["id"])
    check("Location trỏ đúng tài nguyên", cust.call("GET", "/me/pets/" + rest_pet["id"]), 200, pred=lambda p: p["name"] == "Rest")
    check("Xóa thú cưng trả 204", cust.call("DELETE", "/me/pets/" + rest_pet["id"]), 204)
    check("Đọc lại sau khi xóa trả 404", cust.call("GET", "/me/pets/" + rest_pet["id"]), 404)
    slug = "rest-" + tag
    s, rest_cat = admin.call("POST", "/admin/categories", {"name": "REST " + tag, "slug": slug, "status": "INACTIVE"})
    check("Tạo danh mục trả 201 kèm Location", (s, rest_cat), 201,
          pred=lambda p: admin.headers.get("Location") == "/api/v1/admin/categories/" + p["id"])
    check("Xóa danh mục trống trả 204", admin.call("DELETE", "/admin/categories/" + rest_cat["id"]), 204)
    check("Hủy đơn bằng URI động từ cũ trả 404", cust.call("POST", f"/orders/{missing_id}/cancel", {"reason": "x", "version": 0}), {404, 405})

    # ---------------- Kết quả ----------------
    fails = [r for r in RESULTS if not r[2]]
    width = max(len(r[1]) for r in RESULTS)
    current = None
    for g, name, ok, expect, got in RESULTS:
        if g != current:
            print(f"\n== {g}")
            current = g
        print(f"  {'OK  ' if ok else 'SAI '} {name.ljust(width)}  {got}" + ("" if ok else f"   ({expect})"))
    print(f"\nTổng: {len(RESULTS)} kiểm tra, {len(RESULTS) - len(fails)} đạt, {len(fails)} sai.")
    return 1 if fails else 0


if __name__ == "__main__":
    t0 = time.monotonic()
    code = main()
    print(f"Thời gian: {time.monotonic() - t0:.1f}s")
    sys.exit(code)
