import { useEffect, useState, type FormEvent } from "react";
import { api, ApiError, errorMessage } from "../../shared/http";
import { ACCOUNT_STATUS, formatDateTime, label, ROLES } from "../../shared/labels";
import { Alert, Badge, Empty, Field, Loading, PageHead, Pager, STATUS_TONE } from "../../shared/ui";
import type { Page } from "../orders/orderTypes";

interface AdminUser {
  id: string;
  email: string;
  displayName: string;
  phone: string | null;
  role: string;
  status: string;
  createdAt: string;
  version: number;
  orderCount: number;
}

const ERRORS: Record<string, string> = {
  ADMIN_PROTECTED: "Không thể khóa hoặc xóa chính tài khoản đang dùng, hoặc quản trị viên cuối cùng.",
  USER_HAS_ORDERS: "Tài khoản đã có đơn hàng (kể cả đơn hủy) nên chỉ có thể khóa, không xóa.",
  VERSION_CONFLICT: "Tài khoản vừa được thay đổi ở nơi khác. Hãy tải lại.",
};
const message = (e: unknown) => (e instanceof ApiError && ERRORS[e.code] ? ERRORS[e.code] : errorMessage(e));

export function AdminUsers({ currentUserId }: { currentUserId: string }) {
  const [filters, setFilters] = useState({ q: "", status: "", role: "" });
  const [applied, setApplied] = useState(filters);
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<AdminUser> | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [editing, setEditing] = useState<AdminUser | null>(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    api
      .get<Page<AdminUser>>("/admin/users", { ...applied, page, size: 20 })
      .then(setData)
      .catch((e) => setError(message(e)));
  }, [applied, page, reload]);

  function done(text: string) {
    setEditing(null);
    setNotice(text);
    setError("");
    setReload((n) => n + 1);
  }

  async function remove(user: AdminUser) {
    if (!window.confirm(`Xóa tài khoản ${user.email}? Không thể hoàn tác.`)) return;
    try {
      await api.delete("/admin/users/" + user.id);
      done(`Đã xóa ${user.email}.`);
    } catch (e) {
      setError(message(e));
    }
  }

  return (
    <section>
      <PageHead eyebrow="QUẢN TRỊ" title="Người dùng" />
      <form
        className="filters"
        onSubmit={(e) => {
          e.preventDefault();
          setPage(0);
          setApplied(filters);
        }}
      >
        <label className="field">
          <span>Tìm</span>
          <input value={filters.q} onChange={(e) => setFilters({ ...filters, q: e.target.value })} placeholder="Tên hoặc email" />
        </label>
        <label className="field">
          <span>Vai trò</span>
          <select value={filters.role} onChange={(e) => setFilters({ ...filters, role: e.target.value })}>
            <option value="">Tất cả</option>
            <option value="CUSTOMER">Khách hàng</option>
            <option value="ADMIN">Quản trị</option>
          </select>
        </label>
        <label className="field">
          <span>Trạng thái</span>
          <select value={filters.status} onChange={(e) => setFilters({ ...filters, status: e.target.value })}>
            <option value="">Tất cả</option>
            <option value="ACTIVE">Đang hoạt động</option>
            <option value="LOCKED">Đã khóa</option>
          </select>
        </label>
        <button className="button">Lọc</button>
      </form>
      <Alert kind="success">{notice}</Alert>
      <Alert>{error}</Alert>
      {editing && <UserForm user={editing} self={editing.id === currentUserId} onDone={done} onCancel={() => setEditing(null)} />}
      {!data ? (
        !error && <Loading />
      ) : data.items.length === 0 ? (
        <div className="panel">
          <Empty title="Không có tài khoản phù hợp" />
        </div>
      ) : (
        <div className="panel">
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Người dùng</th>
                  <th>Vai trò</th>
                  <th>Trạng thái</th>
                  <th className="num">Đơn</th>
                  <th>Ngày tạo</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {data.items.map((user) => (
                  <tr key={user.id}>
                    <td>
                      {user.displayName}
                      {user.id === currentUserId && <small className="muted"> (bạn)</small>}
                      <br />
                      <small className="muted">
                        {user.email}
                        {user.phone ? " · " + user.phone : ""}
                      </small>
                    </td>
                    <td>{label(ROLES, user.role)}</td>
                    <td>
                      <Badge tone={STATUS_TONE[user.status]}>{label(ACCOUNT_STATUS, user.status)}</Badge>
                    </td>
                    <td className="num">{user.orderCount}</td>
                    <td>{formatDateTime(user.createdAt)}</td>
                    <td className="row-actions">
                      <button className="text-button" onClick={() => setEditing(user)}>
                        Sửa
                      </button>
                      {user.orderCount === 0 && user.id !== currentUserId && (
                        <button className="text-button danger-text" onClick={() => void remove(user)}>
                          Xóa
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

function UserForm({
  user,
  self,
  onDone,
  onCancel,
}: {
  user: AdminUser;
  self: boolean;
  onDone: (text: string) => void;
  onCancel: () => void;
}) {
  const [displayName, setDisplayName] = useState(user.displayName);
  const [phone, setPhone] = useState(user.phone || "");
  const [status, setStatus] = useState(user.status);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!displayName.trim()) {
      setError("Tên hiển thị không được trống.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      await api.patch("/admin/users/" + user.id, {
        displayName: displayName.trim(),
        phone: phone.trim() || null,
        status,
        version: user.version,
      });
      onDone(`Đã cập nhật ${user.email}.`);
    } catch (e) {
      setError(message(e));
      setBusy(false);
    }
  }

  return (
    <form className="panel admin-form" onSubmit={submit} noValidate>
      <h2>Sửa {user.email}</h2>
      <p className="small muted">Email và vai trò chỉ đọc. Tài khoản bị khóa mất quyền ngay ở thao tác kế tiếp.</p>
      <Alert>{error}</Alert>
      <div className="form-grid">
        <Field label="Tên hiển thị">
          <input value={displayName} maxLength={120} onChange={(e) => setDisplayName(e.target.value)} />
        </Field>
        <Field label="Điện thoại">
          <input value={phone} onChange={(e) => setPhone(e.target.value)} />
        </Field>
        <Field label="Trạng thái" hint={self ? "Không thể tự khóa tài khoản đang dùng." : undefined}>
          <select value={status} disabled={self} onChange={(e) => setStatus(e.target.value)}>
            <option value="ACTIVE">Đang hoạt động</option>
            <option value="LOCKED">Khóa</option>
          </select>
        </Field>
      </div>
      <div className="form-actions">
        <button className="button" disabled={busy}>
          {busy ? "Đang lưu…" : "Lưu"}
        </button>
        <button type="button" className="button button--ghost" onClick={onCancel} disabled={busy}>
          Hủy
        </button>
      </div>
    </form>
  );
}
