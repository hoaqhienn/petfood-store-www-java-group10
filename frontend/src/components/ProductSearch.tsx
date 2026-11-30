import { Icon } from "../shared/Icon";

export function ProductSearch() {
  const query = new URLSearchParams(window.location.search).get("q") ?? "";
  return (
    <form className="header-search" action="/products" role="search">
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
