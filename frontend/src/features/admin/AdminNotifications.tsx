import { useEffect, useState } from "react";
import { api, errorMessage } from "../../shared/http";
import { formatDateTime, label, NOTIFICATION_STATUS, NOTIFICATION_TYPE } from "../../shared/labels";
import { Alert, Badge, Empty, Loading, PageHead, Pager, STATUS_TONE } from "../../shared/ui";
import type { Page } from "../orders/orderTypes";

interface Notification {
  id: string;
  type: string;
  status: string;
  attempts: number;
  nextAttemptAt: string;
  createdAt: string;
  sentAt: string | null;
  orderCode: string | null;
  recipient: string | null;
}

export function AdminNotifications() {
  const [status, setStatus] = useState("FAILED");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<Notification> | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [reload, setReload] = useState(0);

  useEffect(() => {
    setData(null);
    api
      .get<Page<Notification>>("/admin/notifications", { status, page, size: 20 })
      .then(setData)
      .catch((e) => setError(errorMessage(e)));
  }, [status, page, reload]);

  async function retry(item: Notification) {
    try {
      await api.post("/admin/notifications/" + item.id + "/retries");
      setNotice("Đã đưa email vào hàng chờ gửi lại. Không tạo lại đơn hay tài khoản.");
      setReload((n) => n + 1);
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <section>
      <PageHead eyebrow="QUẢN TRỊ" title="Email gửi khách" />
      <div className="filters">
        <label className="field">
          <span>Trạng thái</span>
          <select
            value={status}
            onChange={(e) => {
              setPage(0);
              setStatus(e.target.value);
            }}
          >
            <option value="">Tất cả</option>
            {Object.entries(NOTIFICATION_STATUS).map(([value, text]) => (
              <option key={value} value={value}>
                {text}
              </option>
            ))}
          </select>
        </label>
      </div>
      <Alert kind="success">{notice}</Alert>
      <Alert>{error}</Alert>
      {!data ? (
        !error && <Loading />
      ) : data.items.length === 0 ? (
        <div className="panel">
          <Empty title={status === "FAILED" ? "Không có email gửi lỗi" : "Không có email nào"} />
        </div>
      ) : (
        <div className="panel">
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Loại</th>
                  <th>Người nhận</th>
                  <th>Đơn</th>
                  <th>Trạng thái</th>
                  <th className="num">Lần thử</th>
                  <th>Tạo lúc</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {data.items.map((item) => (
                  <tr key={item.id}>
                    <td>{label(NOTIFICATION_TYPE, item.type)}</td>
                    <td>{item.recipient || "—"}</td>
                    <td>{item.orderCode || "—"}</td>
                    <td>
                      <Badge tone={STATUS_TONE[item.status]}>{label(NOTIFICATION_STATUS, item.status)}</Badge>
                    </td>
                    <td className="num">{item.attempts}</td>
                    <td>{formatDateTime(item.createdAt)}</td>
                    <td className="row-actions">
                      {item.status === "FAILED" && (
                        <button className="button button--small" onClick={() => void retry(item)}>
                          Gửi lại
                        </button>
                      )}
                    </td>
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
