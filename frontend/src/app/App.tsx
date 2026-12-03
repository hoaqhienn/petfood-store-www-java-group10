import { useEffect } from "react";
import { Header } from "../components/Header";
import { Footer } from "../components/Footer";
import { Sidebar } from "../components/Sidebar";
import { Hero } from "../components/Hero";
import { ProductListing } from "../features/catalog/ProductListing";
import { ProductDetail } from "../features/catalog/ProductDetail";
import { useSessionCart, CartBusyContext } from "../features/cart/useSessionCart";
import { CartPage } from "../features/cart/CartPage";
import { LoginPage, RegisterPage } from "../features/account/AuthPages";
import { CheckoutPage } from "../features/orders/CheckoutPage";
import { OrderDetailPage, OrdersPage } from "../features/orders/OrderPages";
import { PetsPage } from "../features/pets/PetsPage";
import { AssistantPage } from "../features/assistant/AssistantPage";
import { AdminApp } from "../features/admin/AdminApp";
import { ConsentBanner, Recommendations } from "../features/tracking/TrackingWidgets";
import { Icon } from "../shared/Icon";
import { shopLink } from "../shared/types";

const TITLES: [RegExp, string][] = [
  [/^\/products\/[^/]+$/, "Chi tiết sản phẩm"],
  [/^\/products$/, "Sản phẩm"],
  [/^\/cart$/, "Giỏ hàng"],
  [/^\/checkout$/, "Đặt hàng"],
  [/^\/orders(\/.*)?$/, "Đơn hàng"],
  [/^\/pets$/, "Thú cưng của tôi"],
  [/^\/assistant$/, "Trợ lý chọn món"],
  [/^\/login$/, "Đăng nhập"],
  [/^\/register$/, "Đăng ký"],
  [/^\/admin(\/.*)?$/, "Quản trị"],
];

export function App() {
  const cart = useSessionCart();
  const path = window.location.pathname.replace(/\/$/, "") || "/";
  const detail = /^\/products\/([^/]+)$/.exec(path);
  const order = /^\/orders\/([^/]+)$/.exec(path);
  const isAdmin = path === "/admin" || path.startsWith("/admin/");
  const home = path === "/";
  const store = home || path === "/products" || Boolean(detail) || path === "/cart";
  const title = home ? "Cửa hàng thú cưng" : TITLES.find(([pattern]) => pattern.test(path))?.[1] || "Không tìm thấy";

  useEffect(() => {
    if (!cart.message) return;
    const timer = window.setTimeout(cart.clearMessage, 3500);
    return () => window.clearTimeout(timer);
  }, [cart.message]);

  useEffect(() => {
    document.title = (home ? "" : title + " · ") + "PetFood";
  }, [title, home]);

  function page() {
    if (isAdmin) return <AdminApp path={path} />;
    if (path === "/login") return <LoginPage />;
    if (path === "/register") return <RegisterPage />;
    if (path === "/checkout") return <CheckoutPage />;
    if (path === "/orders") return <OrdersPage />;
    if (order) return <OrderDetailPage id={decodeURIComponent(order[1])} />;
    if (path === "/pets") return <PetsPage />;
    if (path === "/assistant") return <AssistantPage />;
    if (path === "/cart") return <CartPage state={cart} />;
    if (detail) return <ProductDetail id={decodeURIComponent(detail[1])} onAdd={cart.add} />;
    if (home || path === "/products") {
      return (
        <div className="store-layout">
          <Sidebar />
          <div className="store-content">
            {home && <Hero />}
            {home && <Recommendations />}
            <ProductListing home={home} onAdd={cart.add} />
          </div>
        </div>
      );
    }
    return (
      <section className="simple-page">
        <h1>Trang không tồn tại</h1>
        <a className="button" href={shopLink("/")}>
          Về trang chủ
        </a>
      </section>
    );
  }

  return (
    <CartBusyContext.Provider value={cart.busy || !cart.ready}>
      <a className="skip-link" href="#main">
        Đến nội dung chính
      </a>
      <Header count={cart.count} />
      <main className="container" id="main">
        <div className="breadcrumb">
          <a href={shopLink("/")}>Trang chủ</a>
          <span>/</span>
          <span>{title}</span>
        </div>
        {cart.error && store && path !== "/cart" && (
          <div className="notice" role="alert">
            {cart.error} <a href={shopLink("/cart")}>Kiểm tra giỏ hàng</a>
          </div>
        )}
        {page()}
      </main>
      <Footer />
      {!isAdmin && <ConsentBanner />}
      {cart.message && (
        <div className="toast" role="status">
          <Icon name="check" size={20} />
          <span>{cart.message}</span>
          <button className="icon-button" onClick={cart.clearMessage} aria-label="Đóng thông báo">
            <Icon name="close" size={16} />
          </button>
        </div>
      )}
    </CartBusyContext.Provider>
  );
}
