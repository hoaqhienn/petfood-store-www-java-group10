import { useEffect, useState, type FormEvent } from "react";
import { api, ApiError, errorMessage } from "../../shared/http";
import { loginLink, useMe } from "../../shared/session";
import { track } from "../../shared/tracking";
import { formatPrice } from "../../shared/types";
import { Alert, Field, Loading, PageHead } from "../../shared/ui";
import type { OrderSummary, Quote } from "./orderTypes";
import "./Orders.css";

interface CartView {
  revision: number;
  items: { productId: string; quantity: number }[];
}

const PHONE = /^[+0-9][0-9 ()-]{7,19}$/;

/** Một ý định mua = một khóa. Gửi lại khi mất mạng dùng lại khóa này nên không tạo đơn trùng (BR14). */
function keyFor(quoteToken: string) {
  const name = "petfood.checkoutKey." + quoteToken;
  let key = sessionStorage.getItem(name);
  if (!key) {
    key = crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random().toString(16).slice(2);
    sessionStorage.setItem(name, key);
  }
  return key;
}

export function CheckoutPage() {
  const user = useMe();
  const [quote, setQuote] = useState<Quote | null>(null);
  const [empty, setEmpty] = useState(false);
  const [error, setError] = useState("");
  const [stale, setStale] = useState(false);
  const [busy, setBusy] = useState(false);
  const [uncertain, setUncertain] = useState(false);
  const [recipient, setRecipient] = useState({ name: "", phone: "", address: "" });
  const [errors, setErrors] = useState<Record<string, string>>({});

  async function preview() {
    setError("");
    setStale(false);
    setUncertain(false);
    setQuote(null);
    try {
      const cart = await api.get<CartView>("/cart");
      if (cart.items.length === 0) {
        setEmpty(true);
        return;
      }
      const result = await api.post<Quote>("/checkout/preview", { cartRevision: cart.revision });
      setQuote(result);
      track({ name: "checkout_start" });
    } catch (e) {
      setError(
        e instanceof ApiError && e.code === "INSUFFICIENT_STOCK"
          ? "Giỏ có sản phẩm không đủ tồn kho. Hãy giảm số lượng trong giỏ."
          : e instanceof ApiError && e.code === "PRODUCT_UNAVAILABLE"
            ? "Giỏ có sản phẩm đã ngừng bán. Hãy xóa khỏi giỏ."
            : errorMessage(e, "Không lập được báo giá."),
      );
    }
  }

  useEffect(() => {
    if (user === null) window.location.replace(loginLink("/checkout"));
    if (!user) return;
    setRecipient((r) => ({ ...r, name: r.name || user.displayName, phone: r.phone || user.phone || "" }));
    void preview();
  }, [user]);

  function validate() {
    const found: Record<string, string> = {};
    if (!recipient.name.trim() || recipient.name.trim().length > 120) found.name = "Nhập tên người nhận (tối đa 120 ký tự).";
    if (!PHONE.test(recipient.phone.trim())) found.phone = "Số điện thoại chưa hợp lệ.";
    if (!recipient.address.trim() || recipient.address.trim().length > 500) found.address = "Nhập địa chỉ giao hàng (tối đa 500 ký tự).";
    setErrors(found);
    return Object.keys(found).length === 0;
  }

  async function place(event: FormEvent) {
    event.preventDefault();
    if (!quote || !validate()) return;
    setBusy(true);
    setError("");
    try {
      const order = await api.post<OrderSummary>(
        "/orders",
        {
          cartToken: quote.cartToken,
          cartRevision: quote.cartRevision,
          quoteToken: quote.quoteToken,
          paymentMethod: "COD",
          recipient: {
            name: recipient.name.trim(),
            phone: recipient.phone.trim(),
            address: recipient.address.trim(),
          },
        },
        { "Idempotency-Key": keyFor(quote.quoteToken) },
      );
      sessionStorage.removeItem("petfood.checkoutKey." + quote.quoteToken);
      window.location.assign("/orders/" + order.id + "?placed=1");
    } catch (e) {
      setBusy(false);
      if (e instanceof ApiError && ["CART_CHANGED", "QUOTE_EXPIRED", "PRICE_CHANGED"].includes(e.code)) {
        setStale(true);
        setError(
          e.code === "PRICE_CHANGED"
            ? "Giá sản phẩm vừa thay đổi. Hãy xem lại báo giá mới trước khi đặt."
            : e.code === "QUOTE_EXPIRED"
              ? "Báo giá đã hết hạn (10 phút). Hãy lập báo giá mới."
              : "Giỏ hàng vừa thay đổi ở nơi khác. Hãy xem lại báo giá mới.",
        );
      } else if (e instanceof ApiError && (e.status === 0 || e.status >= 500)) {
        // Có thể đơn đã được tạo nhưng mất phản hồi: giữ nguyên khóa để gửi lại an toàn.
        setUncertain(true);
        setError("Chưa xác nhận được kết quả đặt hàng. Bấm Đặt hàng lần nữa để kiểm tra, đơn sẽ không bị tạo trùng.");
      } else {
        setError(errorMessage(e, "Không đặt được đơn hàng."));
      }
    }
  }

  if (user === undefined) return <Loading />;
  if (!user) return <Loading text="Đang chuyển tới trang đăng nhập…" />;

  return (
    <section>
      <PageHead eyebrow="THANH TOÁN KHI NHẬN HÀNG" title="Đặt hàng COD" />
      <Alert>{error}</Alert>
      {stale && (
        <button className="button" onClick={() => void preview()}>
          Lập báo giá mới
        </button>
      )}
      {empty ? (
        <div className="panel empty-state">
          <h2>Giỏ hàng đang trống</h2>
          <a className="button" href="/products?source=api">
            Chọn món cho bé
          </a>
        </div>
      ) : !quote && !error ? (
        <Loading text="Đang lập báo giá từ giỏ hàng…" />
      ) : quote ? (
        <div className="checkout-layout">
          <form className="panel" onSubmit={place} noValidate>
            <h2>Thông tin nhận hàng</h2>
            <div className="form-grid">
              <Field label="Người nhận" error={errors.name}>
                <input
                  autoComplete="name"
                  value={recipient.name}
                  onChange={(e) => setRecipient({ ...recipient, name: e.target.value })}
                />
              </Field>
              <Field label="Số điện thoại" error={errors.phone}>
                <input
                  type="tel"
                  autoComplete="tel"
                  value={recipient.phone}
                  onChange={(e) => setRecipient({ ...recipient, phone: e.target.value })}
                />
              </Field>
              <div className="field--wide">
                <Field label="Địa chỉ giao hàng" error={errors.address}>
                  <textarea
                    autoComplete="street-address"
                    value={recipient.address}
                    onChange={(e) => setRecipient({ ...recipient, address: e.target.value })}
                  />
                </Field>
              </div>
            </div>
            <Alert kind="info">
              Thanh toán khi nhận hàng (COD). Đơn chỉ được tính là đã thanh toán khi cửa hàng thu đủ tiền.
            </Alert>
            <div className="form-actions">
              <button className="button" disabled={busy || stale}>
                {busy ? "Đang đặt hàng…" : uncertain ? "Gửi lại đơn hàng" : "Đặt hàng"}
              </button>
              <a className="button button--ghost" href="/cart?source=api">
                Sửa giỏ hàng
              </a>
            </div>
          </form>
          <aside className="panel">
            <h2>Đơn của bạn</h2>
            <ul className="quote-lines">
              {quote.items.map((line) => (
                <li key={line.productId}>
                  <span>
                    {line.name} <small>× {line.quantity}</small>
                  </span>
                  <strong>{formatPrice(line.lineTotal)}</strong>
                </li>
              ))}
            </ul>
            <dl className="summary-list">
              <div>
                <dt>Tạm tính</dt>
                <dd>{formatPrice(quote.subtotal)}</dd>
              </div>
              <div>
                <dt>Phí giao hàng</dt>
                <dd>{Number(quote.shippingFee) === 0 ? "Miễn phí (bản demo)" : formatPrice(quote.shippingFee)}</dd>
              </div>
              <div className="total">
                <dt>Tổng thanh toán</dt>
                <dd>{formatPrice(quote.grandTotal)}</dd>
              </div>
            </dl>
            <p className="muted small">
              Báo giá giữ đến{" "}
              {new Date(quote.expiresAt).toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit" })}. Giá và tồn kho
              được kiểm tra lại khi đặt.
            </p>
          </aside>
        </div>
      ) : null}
    </section>
  );
}
