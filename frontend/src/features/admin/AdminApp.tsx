import { loginLink, useMe } from "../../shared/session";
import { Loading } from "../../shared/ui";
import { AdminCatalog } from "./AdminCatalog";
import { AdminDashboard } from "./AdminDashboard";
import { AdminNotifications } from "./AdminNotifications";
import { AdminOrderDetail, AdminOrders } from "./AdminOrders";
import { AdminUsers } from "./AdminUsers";
import "./Admin.css";

const SECTIONS = [
  ["/admin", "Tổng quan"],
  ["/admin/orders", "Đơn hàng"],
  ["/admin/products", "Sản phẩm"],
  ["/admin/categories", "Danh mục"],
  ["/admin/users", "Người dùng"],
  ["/admin/notifications", "Email"],
] as const;

export function AdminApp({ path }: { path: string }) {
  const user = useMe();
  if (user === undefined) return <Loading />;
  if (user === null) {
    window.location.replace(loginLink(path));
    return <Loading text="Đang chuyển tới trang đăng nhập…" />;
  }
  if (user.role !== "ADMIN") {
    return (
      <section className="panel">
        <h1>Khu vực quản trị</h1>
        <p className="muted">Tài khoản {user.email} không có quyền quản trị.</p>
        <a className="button" href="/">
          Về cửa hàng
        </a>
      </section>
    );
  }

  const order = /^\/admin\/orders\/([^/]+)$/.exec(path);
  const section = SECTIONS.slice()
    .reverse()
    .find(([href]) => path === href || path.startsWith(href + "/"));
  return (
    <div className="admin-layout">
      <nav className="admin-nav" aria-label="Quản trị">
        <span className="eyebrow">QUẢN TRỊ</span>
        {SECTIONS.map(([href, text]) => (
          <a key={href} href={href} aria-current={section?.[0] === href ? "page" : undefined}>
            {text}
          </a>
        ))}
        <small className="muted">Đăng nhập: {user.displayName}</small>
      </nav>
      <div className="admin-main">
        {order ? (
          <AdminOrderDetail id={decodeURIComponent(order[1])} />
        ) : path === "/admin/orders" ? (
          <AdminOrders />
        ) : path === "/admin/products" ? (
          <AdminCatalog tab="products" />
        ) : path === "/admin/categories" ? (
          <AdminCatalog tab="categories" />
        ) : path === "/admin/users" ? (
          <AdminUsers currentUserId={user.id} />
        ) : path === "/admin/notifications" ? (
          <AdminNotifications />
        ) : path === "/admin" ? (
          <AdminDashboard />
        ) : (
          <section className="panel">
            <h1>Không tìm thấy trang quản trị</h1>
            <a className="button" href="/admin">
              Về tổng quan
            </a>
          </section>
        )}
      </div>
    </div>
  );
}
