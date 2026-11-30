import { AccountPage } from "../features/account/AccountPage";
import { PetsPage } from "../features/pets/PetsPage";
import { OrdersPage } from "../features/orders/OrdersPage";
import { DiscoveryPage } from "../features/assistant/DiscoveryPage";
import { AdminPage } from "../features/admin/AdminPage";
import { useEffect } from "react";
import { Header } from "../components/Header";
import { Footer } from "../components/Footer";
import { Sidebar } from "../components/Sidebar";
import { Hero } from "../components/Hero";
import { ProductListing } from "../features/catalog/ProductListing";
import { ProductDetail } from "../features/catalog/ProductDetail";
import {
  useSessionCart,
  CartBusyContext,
} from "../features/cart/useSessionCart";
import { CartPage } from "../features/cart/CartPage";
import { Icon } from "../shared/Icon";
import { shopLink } from "../shared/types";

export function App() {
  const cart = useSessionCart(true);
  const path = window.location.pathname.replace(/\/$/, "") || "/";
  const detail = /^\/products\/([^/]+)$/.exec(path);
  const isAdmin = path === "/admin" || path.startsWith("/admin/");
  const home = path === "/";
  useEffect(() => {
    if (!cart.message) return;
    const timer = window.setTimeout(cart.clearMessage, 3500);
    return () => window.clearTimeout(timer);
  }, [cart.message]);
  return (
    <CartBusyContext.Provider value={cart.busy || !cart.ready}>
      <a className="skip-link" href="#main">
        Đến nội dung chính
      </a>
      <Header count={cart.count} />
      <main className="container" id="main">
        <div className="breadcrumb">
          <span>Trang chủ</span>
          <span>/</span>
          <span>
            {home
              ? "Cửa hàng thú cưng"
              : isAdmin
                ? "Quản trị"
                : detail
                  ? "Chi tiết sản phẩm"
                  : path === "/cart"
                    ? "Giỏ hàng"
                    : "Sản phẩm"}
          </span>
        </div>
        {cart.error && path !== "/cart" && (
          <div className="notice" role="alert">
            {cart.error} <a href={shopLink("/cart")}>Kiểm tra giỏ hàng</a>
          </div>
        )}
        <nav aria-label="Dịch vụ cửa hàng" className="service-links">
          {[
            ["/account", "Tài khoản"],
            ["/orders", "Đơn của tôi"],
            ["/pets", "Thú cưng"],
            ["/discovery", "Tìm theo nhu cầu"],
            ["/admin", "Quản trị"],
          ].map(([url, label]) => (
            <a key={url} href={url}>
              {label}
            </a>
          ))}
        </nav>
        {isAdmin ? (
          <AdminPage />
        ) : path === "/account" ? (
          <AccountPage />
        ) : path === "/pets" ? (
          <PetsPage />
        ) : path === "/discovery" ? (
          <DiscoveryPage />
        ) : /^\/orders(?:\/[^/]+)?$/.test(path) ? (
          <OrdersPage id={path.split("/")[2]} />
        ) : path === "/cart" ? (
          <CartPage state={cart} />
        ) : detail ? (
          <ProductDetail id={decodeURIComponent(detail[1])} onAdd={cart.add} />
        ) : home || path === "/products" ? (
          <div className="store-layout">
            <Sidebar />
            <div className="store-content">
              {home && <Hero />}
              <ProductListing home={home} onAdd={cart.add} />
            </div>
          </div>
        ) : (
          <section className="simple-page">
            <h1>Trang không tồn tại</h1>
            <a className="button" href={shopLink("/")}>
              Về trang chủ
            </a>
          </section>
        )}
      </main>
      <Footer />
      {cart.message && (
        <div className="toast" role="status">
          <Icon name="check" size={20} />
          <span>{cart.message}</span>
          <button
            className="icon-button"
            onClick={cart.clearMessage}
            aria-label="Đóng thông báo"
          >
            <Icon name="close" size={16} />
          </button>
        </div>
      )}
    </CartBusyContext.Provider>
  );
}
