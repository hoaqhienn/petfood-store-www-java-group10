import { Icon } from "../shared/Icon";
import { PetFoodMenus } from "./PetFoodMenus";
import { ProductSearch } from "./ProductSearch";
import { shopLink } from "../shared/types";
import "./Header.css";

export function Header({ count }: { count: number }) {
  return (
    <>
      <div className="topbar">
        <div className="container">
          <span>Mỗi bữa ngon, thêm một niềm vui.</span>
          <span>
            Thức ăn cho chó & mèo <i /> <a href="/admin">Quản trị</a>
          </span>
        </div>
      </div>
      <header className="store-header">
        <div className="container header-main">
          <a
            href={shopLink("/")}
            className="logo"
            aria-label="PetFood trang chủ"
          >
            <span className="logo-mark">
              <Icon name="paw" size={26} />
            </span>
            <span>
              petfood<span className="logo-dot">.</span>
              <small>ĂN NGON · LỚN KHỎE</small>
            </span>
          </a>
          <ProductSearch />
          <a className="header-cart" href={shopLink("/cart")}>
            <span className="cart-icon">
              <Icon name="bag" size={25} />
              <b>{count}</b>
            </span>
            <span>
              Giỏ hàng
              <small>Giỏ hàng của bạn</small>
            </span>
          </a>
        </div>
      </header>
      <nav className="main-nav" aria-label="Điều hướng chính">
        <div className="container nav-inner">
          <a className="nav-category" href={shopLink("/products")}>
            <Icon name="menu" size={18} /> Danh mục sản phẩm
          </a>
          <a
            href={shopLink("/")}
            aria-current={window.location.pathname === "/" ? "page" : undefined}
          >
            Trang chủ
          </a>
          <PetFoodMenus />
          <a href={shopLink("/products")}>Tất cả sản phẩm</a>
          <span className="nav-note">
            <Icon name="heart" size={15} /> Chọn món bằng cả yêu thương
          </span>
        </div>
      </nav>
    </>
  );
}
