import { useEffect, useState } from "react";
import { api, ApiError, errorMessage } from "../../shared/http";
import { formatDateTime, label, ORDER_STATUS, PAYMENT_STATUS } from "../../shared/labels";
import { isUnauthorized, loginLink } from "../../shared/session";
import { formatPrice } from "../../shared/types";
import { Alert, Badge, Empty, Loading, PageHead, Pager, STATUS_TONE } from "../../shared/ui";
import type { OrderDetail, OrderSummary, Page } from "./orderTypes";
import "./Orders.css";

const STEPS = ["PENDING", "CONFIRMED", "SHIPPING", "COMPLETED"];

export function OrderStatusTrack({ status }: { status: string }) {
  if (status === "CANCELLED") return <Badge tone="muted">Đơn đã hủy</Badge>;
  const current = STEPS.indexOf(status);
  return (
    <ol className="status-track">
      {STEPS.map((step, index) => (
        <li key={step} className={index <= current ? "done" : ""} aria-current={index === current ? "step" : undefined}>
          {label(ORDER_STATUS, step)}
        </li>
      ))}
    </ol>
  );
}

export function OrdersPage() {
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<OrderSummary> | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    setData(null);
    api
      .get<Page<OrderSummary>>("/orders", { page, size: 10 })
      .then(setData)
      .catch((e) => {
        if (isUnauthorized(e)) window.location.replace(loginLink());
        else setError(errorMessage(e));
      });
  }, [page]);

  return (
    <section>
      <PageHead eyebrow="TÀI KHOẢN" title="Đơn hàng của tôi" />
      <Alert>{error}</Alert>
      {!data && !error ? (
        <Loading />
      ) : data && data.items.length === 0 ? (
        <div className="panel">
          <Empty title="Bạn chưa có đơn hàng nào">
            <a className="button" href="/products?source=api">
              Bắt đầu mua sắm
            </a>
          </Empty>
        </div>
      ) : data ? (
        <div className="panel">
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Mã đơn</th>
                  <th>Ngày đặt</th>
                  <th>Trạng thái</th>
                  <th>Thanh toán</th>
                  <th className="num">Tổng tiền</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((order) => (
                  <tr key={order.id}>
                    <td>
                      <a className="link" href={"/orders/" + order.id}>
                        {order.orderCode}
                      </a>
                    </td>
                    <td>{formatDateTime(order.createdAt)}</td>
                    <td>
                      <Badge tone={STATUS_TONE[order.status]}>{label(ORDER_STATUS, order.status)}</Badge>
                    </td>
                    <td>{label(PAYMENT_STATUS, order.paymentStatus)}</td>
                    <td className="num">{formatPrice(order.grandTotal)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager page={data.page} totalPages={data.totalPages} onPage={setPage} />
        </div>
      ) : null}
    </section>
  );
}

export function OrderDetailPage({ id }: { id: string }) {
  const [order, setOrder] = useState<OrderDetail | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState(
    new URLSearchParams(window.location.search).get("placed") === "1"
      ? "Đặt hàng thành công! Cửa hàng sẽ gọi xác nhận và giao hàng; bạn thanh toán khi nhận hàng."
      : "",
  );
  const [cancelling, setCancelling] = useState(false);
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);

  function load() {
    api
      .get<OrderDetail>("/orders/" + encodeURIComponent(id))
      .then(setOrder)
      .catch((e) => {
        if (isUnauthorized(e)) window.location.replace(loginLink());
        else setError(e instanceof ApiError && e.status === 404 ? "Không tìm thấy đơn hàng." : errorMessage(e));
      });
  }

  useEffect(load, [id]);

  async function cancel() {
    if (!order || !reason.trim()) return;
    setBusy(true);
    setError("");
    try {
      await api.post("/orders/" + order.id + "/cancel", { reason: reason.trim(), version: order.version });
      setNotice("Đã hủy đơn. Số lượng sản phẩm đã được hoàn lại kho.");
      setCancelling(false);
      load();
    } catch (e) {
      setError(
        e instanceof ApiError && e.code === "VERSION_CONFLICT"
          ? "Đơn vừa được cửa hàng cập nhật. Đã tải lại, hãy kiểm tra trước khi hủy."
          : e instanceof ApiError && e.code === "INVALID_ORDER_TRANSITION"
            ? "Đơn đã được xác nhận nên không thể tự hủy. Hãy liên hệ cửa hàng."
            : errorMessage(e),
      );
      load();
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <a className="back-link" href="/orders">
        ← Đơn hàng của tôi
      </a>
      <Alert kind="success">{notice}</Alert>
      <Alert>{error}</Alert>
      {!order ? (
        !error && <Loading />
      ) : (
        <>
          <PageHead eyebrow={"ĐẶT LÚC " + formatDateTime(order.createdAt)} title={"Đơn " + order.orderCode}>
            <Badge tone={STATUS_TONE[order.paymentStatus]}>{label(PAYMENT_STATUS, order.paymentStatus)}</Badge>
          </PageHead>
          <div className="panel">
            <OrderStatusTrack status={order.status} />
          </div>
          <div className="checkout-layout">
            <div className="panel">
              <h2>Sản phẩm</h2>
              <OrderLines order={order} />
            </div>
            <aside className="panel">
              <h2>Giao tới</h2>
              <p className="recipient">
                <strong>{order.recipient.name}</strong>
                <br />
                {order.recipient.phone}
                <br />
                {order.recipient.address}
              </p>
              {order.status === "PENDING" &&
                (cancelling ? (
                  <div className="cancel-box">
                    <label className="field">
                      <span>Lý do hủy</span>
                      <textarea
                        maxLength={500}
                        value={reason}
                        onChange={(e) => setReason(e.target.value)}
                        placeholder="Ví dụ: đặt nhầm số lượng"
                      />
                    </label>
                    <div className="form-actions">
                      <button className="button button--danger" disabled={busy || !reason.trim()} onClick={() => void cancel()}>
                        Xác nhận hủy đơn
                      </button>
                      <button className="button button--ghost" disabled={busy} onClick={() => setCancelling(false)}>
                        Giữ đơn
                      </button>
                    </div>
                  </div>
                ) : (
                  <button className="button button--ghost" onClick={() => setCancelling(true)}>
                    Hủy đơn
                  </button>
                ))}
            </aside>
          </div>
        </>
      )}
    </section>
  );
}

export function OrderLines({ order }: { order: OrderDetail }) {
  return (
    <>
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Sản phẩm</th>
              <th className="num">Đơn giá</th>
              <th className="num">SL</th>
              <th className="num">Thành tiền</th>
            </tr>
          </thead>
          <tbody>
            {order.items.map((line) => (
              <tr key={line.productId}>
                <td>
                  {line.name}
                  <br />
                  <small className="muted">{line.sku}</small>
                </td>
                <td className="num">{formatPrice(line.unitPrice)}</td>
                <td className="num">{line.quantity}</td>
                <td className="num">{formatPrice(line.lineTotal)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <dl className="summary-list order-totals">
        <div>
          <dt>Tạm tính</dt>
          <dd>{formatPrice(order.subtotal)}</dd>
        </div>
        <div>
          <dt>Phí giao hàng</dt>
          <dd>{Number(order.shippingFee) === 0 ? "Miễn phí" : formatPrice(order.shippingFee)}</dd>
        </div>
        <div className="total">
          <dt>Tổng cộng</dt>
          <dd>{formatPrice(order.grandTotal)}</dd>
        </div>
      </dl>
    </>
  );
}
