import { useState } from "react";
import { call, type Page } from "../../shared/service";
import { Resource, Screen, useAction } from "../../shared/Screen";
import { formatPrice } from "../../shared/types";
type Order = {
  id: string;
  orderCode: string;
  status: string;
  grandTotal: string;
  version: number;
  recipient: { name: string; address: string };
  items: {
    productId: string;
    name: string;
    quantity: number;
    lineTotal: string;
  }[];
};
export function OrdersPage({ id }: { id?: string }) {
  const [page, setPage] = useState(0),
    [key, refresh] = useState(0);
  const a = useAction();
  return (
    <Screen title={id ? "Chi tiết đơn hàng" : "Đơn của tôi"}>
      {id ? (
        <Resource<Order> key={key} path={"/orders/" + encodeURIComponent(id)}>
          {(o) => (
            <>
              <h2>{o.orderCode}</h2>
              <p>
                {o.status} · {formatPrice(o.grandTotal)}
              </p>
              <p>
                {o.recipient.name} · {o.recipient.address}
              </p>
              {o.items.map((i) => (
                <article key={i.productId}>
                  {i.name} × {i.quantity} · {formatPrice(i.lineTotal)}
                </article>
              ))}
              {o.status === "PENDING" && (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    const reason = new FormData(e.currentTarget).get("reason");
                    void a.run(async () => {
                      await call("/orders/" + id + "/cancel", "POST", {
                        reason,
                        version: o.version,
                      });
                      refresh(key + 1);
                    });
                  }}
                >
                  <label>
                    Lý do hủy
                    <input name="reason" required maxLength={500} />
                  </label>
                  <button disabled={a.busy}>Xác nhận hủy đơn</button>
                </form>
              )}
              <a href="/orders">Về danh sách đơn</a>
            </>
          )}
        </Resource>
      ) : (
        <Resource<Page<Order>> path={"/orders?page=" + page}>
          {(data) => (
            <>
              {!data.items.length && <p>Bạn chưa có đơn hàng.</p>}
              {data.items.map((o) => (
                <article key={o.id}>
                  <a href={"/orders/" + o.id}>{o.orderCode}</a> · {o.status} ·{" "}
                  {formatPrice(o.grandTotal)}
                </article>
              ))}
              <button disabled={!page} onClick={() => setPage(page - 1)}>
                Trang trước
              </button>
              <button
                disabled={page + 1 >= data.totalPages}
                onClick={() => setPage(page + 1)}
              >
                Trang sau
              </button>
            </>
          )}
        </Resource>
      )}
      <p role="status">{a.message}</p>
    </Screen>
  );
}
