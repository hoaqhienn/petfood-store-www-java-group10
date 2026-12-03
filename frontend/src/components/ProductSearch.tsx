import { Icon } from "../shared/Icon";
import { isDemo } from "../shared/types";

export function ProductSearch() {
  const query = new URLSearchParams(window.location.search).get("q") ?? "";
  return (
    <form className="header-search" action="/products" role="search">
      {/* Giữ chế độ demo khi chuyển sang trang kết quả. */}
      {isDemo && <input type="hidden" name="source" value="demo" />}
      <Icon name="search" size={19} />
      <input
        aria-label="Tìm kiếm sản phẩm"
        name="q"
        type="search"
        placeholder="Tìm sản phẩm, ví dụ: hạt cá hồi"
        defaultValue={query}
        maxLength={200}
      />
      <button type="submit">Tìm kiếm</button>
    </form>
  );
}
