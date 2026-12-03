import { useEffect, useState } from "react";
import { api, ApiError, errorMessage } from "../../shared/http";
import { formatDateTime, label, NEXT_STATUS, ORDER_STATUS, PAYMENT_STATUS } from "../../shared/labels";
import { formatPrice } from "../../shared/types";
import { Alert, Badge, Empty, Loading, PageHead, Pager, STATUS_TONE } from "../../shared/ui";
import { OrderStatusTrack } from "../orders/OrderPages";
import type { OrderDetail, OrderSummary, Page } from "../orders/orderTypes";

interface Entry {
  order: OrderSummary;
  customerId: string;
  customerName: string;
  customerEmail: string;
}

const ERRORS: Record<string, string> = {
  VERSION_CONFLICT: "Đơn vừa được thay đổi ở nơi khác. Đã tải lại, hãy kiểm tra rồi thao tác lại.",
  INVALID_ORDER_TRANSITION: "Không thể chuyển sang trạng thái này từ trạng thái hiện tại.",
  INSUFFICIENT_STOCK: "Không đủ tồn kho để tăng số lượng.",
  PRODUCT_UNAVAILABLE: "Sản phẩm đã ngừng bán nên không thể tăng số lượng.",
};

export function AdminOrders() {
  const [filters, setFilters] = useState({ orderCode: "", customer: "", status: "", dateFrom: "", dateTo: "" });
  const [applied, setApplied] = useState(filters);
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<Entry> | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    setData(null);
    setError("");
    api
      .get<Page<Entry>>("/admin/orders", { ...applied, page, size: 20 })
      .then(setData)
      .catch((e) => setError(errorMessage(e)));
  }, [applied, page]);

  const set = (key: keyof typeof filters) => (e: { target: { value: string } }) =>
    setFilters({ ...filters, [key]: e.target.value });

  return (
    <section>
      <PageHead eyebrow="QUẢN TRỊ" title="Đơn hàng" />
      <form
        className="filters"
        onSubmit={(e) => {
          e.preventDefault();
          setPage(0);
          setApplied(filters);
        }}
      >
        <label className="field">
          <span>Mã đơn</span>
          <input value={filters.orderCode} onChange={set("orderCode")} placeholder="PF-…" />
        </label>
        <label className="field">
          <span>Khách hàng</span>
          <input value={filters.customer} onChange={set("customer")} placeholder="Tên hoặc email" />
        </label>
        <label className="field">
          <span>Trạng thái</span>
          <select value={filters.status} onChange={set("status")}>
            <option value="">Tất cả</option>
            {Object.entries(ORDER_STATUS).map(([value, text]) => (
              <option key={value} value={value}>
                {text}
              </option>
            ))}
          </select>
        </label>
        <label className="field">
          <span>Từ ngày</span>
          <input type="date" value={filters.dateFrom} onChange={set("dateFrom")} />
        </label>
        <label className="field">
          <span>Đến ngày</span>
          <input type="date" value={filters.dateTo} onChange={set("dateTo")} />
        </label>
        <button className="button">Lọc</button>
      </form>
      <Alert>{error}</Alert>
      {!data ? (
        !error && <Loading />
      ) : data.items.length === 0 ? (
        <div className="panel">
          <Empty title="Không có đơn phù hợp" />
        </div>
      ) : (
        <div className="panel">
          <p className="small muted">{data.totalElements} đơn · mới nhất trước</p>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Mã đơn</th>
                  <th>Khách hàng</th>
                  <th>Ngày đặt</th>
                  <th>Trạng thái</th>
                  <th>Thanh toán</th>
                  <th className="num">Tổng</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map(({ order, customerName, customerEmail }) => (
                  <tr key={order.id}>
                    <td>
                      <a className="link" href={"/admin/orders/" + order.id}>
                        {order.orderCode}
                      </a>
                    </td>
                    <td>
                      {customerName}
                      <br />
                      <small className="muted">{customerEmail}</small>
                    </td>
                    <td>{formatDateTime(order.createdAt)}</td>
                    <td>
                      <Badge tone={STATUS_TONE[order.status]}>{label(ORDER_STATUS, order.status)}</Badge>
                    </td>
                    <td>
                      <Badge tone={STATUS_TONE[order.paymentStatus]}>{label(PAYMENT_STATUS, order.paymentStatus)}</Badge>
                    </td>
                    <td className="num">{formatPrice(order.grandTotal)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager page={data.page} totalPages={data.totalPages} onPage={setPage} />
        </div>
      )}
    </section>
  );
}

export function AdminOrderDetail({ id }: { id: string }) {
  const [order, setOrder] = useState<OrderDetail | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [target, setTarget] = useState("");
  const [reason, setReason] = useState("");
  const [codReceived, setCodReceived] = useState(false);
  const [quantities, setQuantities] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);

  function load() {
    api
      .get<OrderDetail>("/admin/orders/" + encodeURIComponent(id))
      .then((value) => {
        setOrder(value);
        setQuantities(Object.fromEntries(value.items.map((line) => [line.productId, String(line.quantity)])));
      })
      .catch((e) => setError(e instanceof ApiError && e.status === 404 ? "Không tìm thấy đơn hàng." : errorMessage(e)));
  }
  useEffect(load, [id]);

  async function run(action: () => Promise<OrderDetail>, success: string) {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const updated = await action();
      setOrder(updated);
      setQuantities(Object.fromEntries(updated.items.map((line) => [line.productId, String(line.quantity)])));
      setNotice(success);
      setTarget("");
      setReason("");
      setCodReceived(false);
    } catch (e) {
      setError(e instanceof ApiError && ERRORS[e.code] ? ERRORS[e.code] : errorMessage(e));
      if (e instanceof ApiError && e.code === "VERSION_CONFLICT") load();
    } finally {
      setBusy(false);
    }
  }

  function transition() {
    if (!order || !target) return;
    void run(
      () =>
        api.post<OrderDetail>(`/admin/orders/${order.id}/transitions`, {
          toStatus: target,
          reason: reason.trim() || undefined,
          version: order.version,
          codReceived: target === "COMPLETED" ? codReceived : undefined,
        }),
      "Đã chuyển đơn sang " + label(ORDER_STATUS, target) + ".",
    );
  }

  function changeQuantity(productId: string) {
    if (!order) return;
    const value = Number(quantities[productId]);
    if (!Number.isInteger(value) || value < 1 || value > 99) {
      setError("Số lượng phải là số nguyên từ 1 đến 99. Muốn bỏ cả đơn hãy hủy đơn.");
      return;
    }
    const why = window.prompt("Lý do sửa số lượng (bắt buộc):", "Khách yêu cầu");
    if (!why || !why.trim()) return;
    void run(
      () =>
        api.patch<OrderDetail>(`/admin/orders/${order.id}/items/${productId}`, {
          quantity: value,
          reason: why.trim(),
          version: order.version,
        }),
      "Đã cập nhật số lượng, tồn kho và tổng tiền.",
    );
  }

  const editable = order && ["PENDING", "CONFIRMED"].includes(order.status);
  const next = order ? NEXT_STATUS[order.status] || [] : [];
  const needsReason = target === "CANCELLED";
  const ready = target && (!needsReason || reason.trim()) && (target !== "COMPLETED" || codReceived);

  return (
    <section>
      <a className="back-link" href="/admin/orders">
        ← Danh sách đơn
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
          <div className="admin-columns">
            <div className="panel">
              <h2>Dòng hàng</h2>
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Sản phẩm</th>
                      <th className="num">Đơn giá</th>
                      <th className="num">Số lượng</th>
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
                        <td className="num">
                          {editable ? (
                            <span className="qty-edit">
                              <input
                                aria-label={"Số lượng " + line.name}
                                type="number"
                                min={1}
                                max={99}
                                value={quantities[line.productId] ?? ""}
                                onChange={(e) => setQuantities({ ...quantities, [line.productId]: e.target.value })}
                              />
                              <button
                                className="button button--small"
                                disabled={busy || quantities[line.productId] === String(line.quantity)}
                                onClick={() => changeQuantity(line.productId)}
                              >
                                Lưu
                              </button>
                            </span>
                          ) : (
                            line.quantity
                          )}
                        </td>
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
                <div className="total">
                  <dt>Tổng cộng</dt>
                  <dd>{formatPrice(order.grandTotal)}</dd>
                </div>
              </dl>
              {editable && (
                <p className="small muted">Tăng số lượng sẽ trừ thêm tồn kho; giảm sẽ hoàn lại kho. Giá giữ theo lúc đặt.</p>
              )}
            </div>
            <aside className="panel">
              <h2>Người nhận</h2>
              <p className="recipient">
                <strong>{order.recipient.name}</strong>
                <br />
                {order.recipient.phone}
                <br />
                {order.recipient.address}
              </p>
              <h2>Xử lý đơn</h2>
              {next.length === 0 ? (
                <p className="muted small">Đơn đã kết thúc, không thể thay đổi.</p>
              ) : (
                <div className="transition-box">
                  <div className="transition-options">
                    {next.map((status) => (
                      <button
                        key={status}
                        className={
                          "button button--small " + (target === status ? "" : status === "CANCELLED" ? "button--ghost danger-text" : "button--ghost")
                        }
                        onClick={() => setTarget(status)}
                      >
                        {status === "CANCELLED" ? "Hủy đơn" : "→ " + label(ORDER_STATUS, status)}
                      </button>
                    ))}
                  </div>
                  {target && (
                    <>
                      <label className="field">
                        <span>Ghi chú{needsReason ? " (bắt buộc)" : ""}</span>
                        <textarea maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
                      </label>
                      {target === "COMPLETED" && (
                        <label className="checkbox">
                          <input type="checkbox" checked={codReceived} onChange={(e) => setCodReceived(e.target.checked)} />
                          Đã giao hàng và thu đủ {formatPrice(order.grandTotal)}
                        </label>
                      )}
                      <button className="button" disabled={busy || !ready} onClick={transition}>
                        Xác nhận {target === "CANCELLED" ? "hủy đơn" : "chuyển trạng thái"}
                      </button>
                    </>
                  )}
                </div>
              )}
            </aside>
          </div>
        </>
      )}
    </section>
  );
}
