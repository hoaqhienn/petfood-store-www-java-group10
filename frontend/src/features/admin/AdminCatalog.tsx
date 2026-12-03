import { useEffect, useState, type FormEvent } from "react";
import { api, ApiError, errorMessage } from "../../shared/http";
import { label, LIFE_STAGES, SPECIES } from "../../shared/labels";
import { formatPrice } from "../../shared/types";
import { Alert, Badge, Empty, Field, Loading, PageHead, Pager, STATUS_TONE } from "../../shared/ui";
import type { Page } from "../orders/orderTypes";

interface AdminProduct {
  id: string;
  sku: string;
  name: string;
  description: string;
  species: string;
  lifeStage: string;
  brand: string;
  weightGrams: number;
  price: string;
  availableStock: number;
  imageUrl: string | null;
  status: string;
  version: number;
  categoryId: string;
  categoryName: string;
  categoryStatus: string;
}

interface Category {
  id: string;
  name: string;
  slug: string;
  status: string;
  version: number;
  productCount: number;
}

const ERRORS: Record<string, string> = {
  DUPLICATE_VALUE: "SKU hoặc slug đã tồn tại.",
  VERSION_CONFLICT: "Dữ liệu vừa thay đổi (có thể do khách vừa mua). Hãy tải lại rồi thao tác lại.",
  PRODUCT_REFERENCED: "Sản phẩm đã có trong đơn hàng (kể cả đơn hủy) nên không xóa được. Hãy chuyển sang Ngừng bán.",
  CATEGORY_NOT_EMPTY: "Danh mục còn sản phẩm (kể cả sản phẩm ẩn) nên chưa xóa được.",
  INVALID_STOCK: "Tồn kho sau điều chỉnh không được âm.",
};
const message = (e: unknown) => (e instanceof ApiError && ERRORS[e.code] ? ERRORS[e.code] : errorMessage(e));

const STATUS_LABEL: Record<string, string> = { ACTIVE: "Đang bán", INACTIVE: "Ngừng bán" };

export function AdminCatalog({ tab }: { tab: "products" | "categories" }) {
  return (
    <section>
      <PageHead eyebrow="QUẢN TRỊ" title={tab === "products" ? "Sản phẩm & tồn kho" : "Danh mục"} />
      {tab === "products" ? <Products /> : <Categories />}
    </section>
  );
}

function useCategories() {
  const [categories, setCategories] = useState<Category[]>([]);
  useEffect(() => {
    api
      .get<Page<Category>>("/admin/categories", { size: 100 })
      .then((page) => setCategories(page.items))
      .catch(() => setCategories([]));
  }, []);
  return categories;
}

function Products() {
  const categories = useCategories();
  const [filters, setFilters] = useState({ q: "", categoryId: "", status: "" });
  const [applied, setApplied] = useState(filters);
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<AdminProduct> | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [editing, setEditing] = useState<AdminProduct | "new" | null>(null);
  const [adjusting, setAdjusting] = useState<AdminProduct | null>(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    setError("");
    api
      .get<Page<AdminProduct>>("/admin/products", { ...applied, page, size: 20 })
      .then(setData)
      .catch((e) => setError(message(e)));
  }, [applied, page, reload]);

  function done(text: string) {
    setEditing(null);
    setAdjusting(null);
    setNotice(text);
    setReload((n) => n + 1);
  }

  async function remove(product: AdminProduct) {
    if (!window.confirm(`Xóa vĩnh viễn ${product.sku}? Chỉ xóa được sản phẩm chưa từng có trong đơn hàng.`)) return;
    try {
      await api.delete("/admin/products/" + product.id);
      done(`Đã xóa ${product.sku}.`);
    } catch (e) {
      setError(message(e));
    }
  }

  return (
    <>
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
          <input value={filters.q} onChange={(e) => setFilters({ ...filters, q: e.target.value })} placeholder="Tên hoặc SKU" />
        </label>
        <label className="field">
          <span>Danh mục</span>
          <select value={filters.categoryId} onChange={(e) => setFilters({ ...filters, categoryId: e.target.value })}>
            <option value="">Tất cả</option>
            {categories.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>
        </label>
        <label className="field">
          <span>Trạng thái</span>
          <select value={filters.status} onChange={(e) => setFilters({ ...filters, status: e.target.value })}>
            <option value="">Tất cả</option>
            <option value="ACTIVE">Đang bán</option>
            <option value="INACTIVE">Ngừng bán</option>
          </select>
        </label>
        <button className="button">Lọc</button>
        <button type="button" className="button button--ghost" onClick={() => setEditing("new")}>
          + Thêm sản phẩm
        </button>
      </form>
      <Alert kind="success">{notice}</Alert>
      <Alert>{error}</Alert>
      {editing && (
        <ProductForm
          product={editing === "new" ? null : editing}
          categories={categories}
          onDone={done}
          onCancel={() => setEditing(null)}
        />
      )}
      {adjusting && <StockForm product={adjusting} onDone={done} onCancel={() => setAdjusting(null)} />}
      {!data ? (
        !error && <Loading />
      ) : data.items.length === 0 ? (
        <div className="panel">
          <Empty title="Không có sản phẩm phù hợp" />
        </div>
      ) : (
        <div className="panel">
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>SKU</th>
                  <th>Sản phẩm</th>
                  <th>Danh mục</th>
                  <th className="num">Giá</th>
                  <th className="num">Tồn</th>
                  <th>Trạng thái</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {data.items.map((product) => (
                  <tr key={product.id}>
                    <td>
                      <code>{product.sku}</code>
                    </td>
                    <td>
                      {product.name}
                      <br />
                      <small className="muted">
                        {label(SPECIES, product.species)} · {label(LIFE_STAGES, product.lifeStage)} · {product.brand}
                      </small>
                    </td>
                    <td>
                      {product.categoryName}
                      {product.categoryStatus !== "ACTIVE" && (
                        <>
                          {" "}
                          <Badge tone="muted">ẩn</Badge>
                        </>
                      )}
                    </td>
                    <td className="num">{formatPrice(product.price)}</td>
                    <td className={"num" + (product.availableStock === 0 ? " danger-text" : "")}>{product.availableStock}</td>
                    <td>
                      <Badge tone={STATUS_TONE[product.status]}>{STATUS_LABEL[product.status]}</Badge>
                    </td>
                    <td className="row-actions">
                      <button className="text-button" onClick={() => setEditing(product)}>
                        Sửa
                      </button>
                      <button className="text-button" onClick={() => setAdjusting(product)}>
                        Tồn kho
                      </button>
                      <button className="text-button danger-text" onClick={() => void remove(product)}>
                        Xóa
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager page={data.page} totalPages={data.totalPages} onPage={setPage} />
        </div>
      )}
    </>
  );
}

function ProductForm({
  product,
  categories,
  onDone,
  onCancel,
}: {
  product: AdminProduct | null;
  categories: Category[];
  onDone: (text: string) => void;
  onCancel: () => void;
}) {
  const [form, setForm] = useState({
    categoryId: product?.categoryId || categories[0]?.id || "",
    sku: product?.sku || "",
    name: product?.name || "",
    description: product?.description || "",
    species: product?.species || "DOG",
    lifeStage: product?.lifeStage || "ADULT",
    brand: product?.brand || "",
    weightGrams: product ? String(product.weightGrams) : "",
    price: product?.price || "",
    imageUrl: product?.imageUrl || "",
    status: product?.status || "ACTIVE",
    initialStock: "0",
  });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm({ ...form, [key]: e.target.value });

  // Danh mục có thể tải xong sau khi mở form thêm mới.
  useEffect(() => {
    if (!form.categoryId && categories.length) setForm((f) => ({ ...f, categoryId: categories[0].id }));
  }, [categories, form.categoryId]);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const weight = Number(form.weightGrams);
    const price = form.price.replace(/\D/g, "");
    if (!form.categoryId || !form.sku.trim() || !form.name.trim() || !form.brand.trim()) {
      setError("Hãy điền danh mục, SKU, tên và thương hiệu.");
      return;
    }
    if (!Number.isInteger(weight) || weight < 1) {
      setError("Khối lượng là số gram nguyên lớn hơn 0.");
      return;
    }
    if (!/^[1-9][0-9]{0,11}$/.test(price)) {
      setError("Giá là số đồng nguyên lớn hơn 0.");
      return;
    }
    const body: Record<string, unknown> = {
      categoryId: form.categoryId,
      sku: form.sku.trim(),
      name: form.name.trim(),
      description: form.description.trim(),
      species: form.species,
      lifeStage: form.lifeStage,
      brand: form.brand.trim(),
      weightGrams: weight,
      price,
      imageUrl: form.imageUrl.trim() || null,
      status: form.status,
    };
    setBusy(true);
    setError("");
    try {
      if (product) {
        await api.patch("/admin/products/" + product.id, { ...body, version: product.version });
        onDone(`Đã cập nhật ${body.sku}.`);
      } else {
        const stock = Number(form.initialStock || 0);
        if (!Number.isInteger(stock) || stock < 0) throw new Error("Tồn ban đầu là số nguyên không âm.");
        await api.post("/admin/products", { ...body, initialStock: stock });
        onDone(`Đã thêm ${body.sku}.`);
      }
    } catch (e) {
      setError(message(e));
      setBusy(false);
    }
  }

  return (
    <form className="panel admin-form" onSubmit={submit} noValidate>
      <h2>{product ? "Sửa " + product.sku : "Thêm sản phẩm"}</h2>
      <Alert>{error}</Alert>
      <div className="form-grid">
        <Field label="Danh mục">
          <select value={form.categoryId} onChange={set("categoryId")}>
            {categories.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
                {c.status !== "ACTIVE" ? " (ẩn)" : ""}
              </option>
            ))}
          </select>
        </Field>
        <Field label="SKU" hint="Chữ, số, dấu chấm, gạch; lưu dạng chữ hoa.">
          <input value={form.sku} onChange={set("sku")} maxLength={64} />
        </Field>
        <div className="field--wide">
          <Field label="Tên sản phẩm">
            <input value={form.name} onChange={set("name")} maxLength={200} />
          </Field>
        </div>
        <div className="field--wide">
          <Field label="Mô tả">
            <textarea value={form.description} onChange={set("description")} maxLength={5000} />
          </Field>
        </div>
        <Field label="Loài">
          <select value={form.species} onChange={set("species")}>
            {Object.entries(SPECIES).map(([value, text]) => (
              <option key={value} value={value}>
                {text}
              </option>
            ))}
          </select>
        </Field>
        <Field label="Độ tuổi">
          <select value={form.lifeStage} onChange={set("lifeStage")}>
            {Object.entries(LIFE_STAGES).map(([value, text]) => (
              <option key={value} value={value}>
                {text}
              </option>
            ))}
          </select>
        </Field>
        <Field label="Thương hiệu">
          <input value={form.brand} onChange={set("brand")} maxLength={120} />
        </Field>
        <Field label="Khối lượng (gram)">
          <input inputMode="numeric" value={form.weightGrams} onChange={set("weightGrams")} />
        </Field>
        <Field label="Giá (đồng)">
          <input inputMode="numeric" value={form.price} onChange={set("price")} />
        </Field>
        <Field label="Trạng thái">
          <select value={form.status} onChange={set("status")}>
            <option value="ACTIVE">Đang bán</option>
            <option value="INACTIVE">Ngừng bán (ẩn khỏi cửa hàng)</option>
          </select>
        </Field>
        <div className="field--wide">
          <Field label="Ảnh (URL)" hint="Không bắt buộc. Bắt đầu bằng http(s):// hoặc /.">
            <input value={form.imageUrl} onChange={set("imageUrl")} maxLength={500} />
          </Field>
        </div>
        {!product && (
          <Field label="Tồn ban đầu" hint="Sau này chỉ thay đổi tồn qua Điều chỉnh tồn.">
            <input inputMode="numeric" value={form.initialStock} onChange={set("initialStock")} />
          </Field>
        )}
      </div>
      <div className="form-actions">
        <button className="button" disabled={busy}>
          {busy ? "Đang lưu…" : "Lưu sản phẩm"}
        </button>
        <button type="button" className="button button--ghost" onClick={onCancel} disabled={busy}>
          Hủy
        </button>
      </div>
    </form>
  );
}

function StockForm({
  product,
  onDone,
  onCancel,
}: {
  product: AdminProduct;
  onDone: (text: string) => void;
  onCancel: () => void;
}) {
  const [delta, setDelta] = useState("");
  const [reason, setReason] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const value = Number(delta);
  const valid = Number.isInteger(value) && value !== 0 && reason.trim();

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!valid) return;
    setBusy(true);
    setError("");
    try {
      await api.post(`/admin/products/${product.id}/stock-adjustments`, {
        delta: value,
        reason: reason.trim(),
        version: product.version,
      });
      onDone(`Đã điều chỉnh tồn ${product.sku}: ${value > 0 ? "+" : ""}${value}.`);
    } catch (e) {
      setError(message(e));
      setBusy(false);
    }
  }

  return (
    <form className="panel admin-form" onSubmit={submit}>
      <h2>Điều chỉnh tồn · {product.sku}</h2>
      <p className="small muted">
        Tồn hiện tại: <strong>{product.availableStock}</strong>. Nhập số dương để nhập thêm, số âm để trừ (hỏng, kiểm kê…).
      </p>
      <Alert>{error}</Alert>
      <div className="form-grid">
        <Field label="Thay đổi (+/-)">
          <input inputMode="numeric" value={delta} onChange={(e) => setDelta(e.target.value)} placeholder="Ví dụ: 10 hoặc -2" />
        </Field>
        <Field label="Lý do">
          <input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} placeholder="Nhập hàng, kiểm kê…" />
        </Field>
      </div>
      {Number.isInteger(value) && value !== 0 && (
        <p className="small">Tồn sau điều chỉnh: {product.availableStock + value}</p>
      )}
      <div className="form-actions">
        <button className="button" disabled={busy || !valid}>
          Lưu điều chỉnh
        </button>
        <button type="button" className="button button--ghost" onClick={onCancel} disabled={busy}>
          Hủy
        </button>
      </div>
    </form>
  );
}

function slugify(text: string) {
  return text
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .replace(/đ/gi, "d")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 80);
}

function Categories() {
  const [data, setData] = useState<Page<Category> | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [editing, setEditing] = useState<Category | "new" | null>(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    api
      .get<Page<Category>>("/admin/categories", { size: 100 })
      .then(setData)
      .catch((e) => setError(message(e)));
  }, [reload]);

  function done(text: string) {
    setEditing(null);
    setNotice(text);
    setError("");
    setReload((n) => n + 1);
  }

  async function remove(category: Category) {
    if (!window.confirm(`Xóa danh mục ${category.name}?`)) return;
    try {
      await api.delete("/admin/categories/" + category.id);
      done(`Đã xóa ${category.name}.`);
    } catch (e) {
      setError(message(e));
    }
  }

  return (
    <>
      <div className="form-actions top-actions">
        <button className="button" onClick={() => setEditing("new")}>
          + Thêm danh mục
        </button>
      </div>
      <Alert kind="success">{notice}</Alert>
      <Alert>{error}</Alert>
      {editing && <CategoryForm category={editing === "new" ? null : editing} onDone={done} onCancel={() => setEditing(null)} />}
      {!data ? (
        !error && <Loading />
      ) : (
        <div className="panel">
          <table className="data-table">
            <thead>
              <tr>
                <th>Tên</th>
                <th>Slug</th>
                <th className="num">Sản phẩm</th>
                <th>Trạng thái</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {data.items.map((category) => (
                <tr key={category.id}>
                  <td>{category.name}</td>
                  <td>
                    <code>{category.slug}</code>
                  </td>
                  <td className="num">{category.productCount}</td>
                  <td>
                    <Badge tone={STATUS_TONE[category.status]}>{category.status === "ACTIVE" ? "Hiển thị" : "Ẩn"}</Badge>
                  </td>
                  <td className="row-actions">
                    <button className="text-button" onClick={() => setEditing(category)}>
                      Sửa
                    </button>
                    <button className="text-button danger-text" onClick={() => void remove(category)}>
                      Xóa
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}

function CategoryForm({
  category,
  onDone,
  onCancel,
}: {
  category: Category | null;
  onDone: (text: string) => void;
  onCancel: () => void;
}) {
  const [name, setName] = useState(category?.name || "");
  const [slug, setSlug] = useState(category?.slug || "");
  const [status, setStatus] = useState(category?.status || "ACTIVE");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim() || !/^[a-z0-9]+(-[a-z0-9]+)*$/.test(slug)) {
      setError("Cần tên và slug chỉ gồm chữ thường không dấu, số, dấu gạch ngang.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      if (category) {
        await api.patch("/admin/categories/" + category.id, { name: name.trim(), slug, status, version: category.version });
      } else {
        await api.post("/admin/categories", { name: name.trim(), slug, status });
      }
      onDone(category ? `Đã cập nhật ${name.trim()}.` : `Đã thêm ${name.trim()}.`);
    } catch (e) {
      setError(message(e));
      setBusy(false);
    }
  }

  return (
    <form className="panel admin-form" onSubmit={submit} noValidate>
      <h2>{category ? "Sửa danh mục" : "Thêm danh mục"}</h2>
      <Alert>{error}</Alert>
      <div className="form-grid">
        <Field label="Tên">
          <input
            value={name}
            maxLength={120}
            onChange={(e) => {
              setName(e.target.value);
              if (!category) setSlug(slugify(e.target.value));
            }}
          />
        </Field>
        <Field label="Slug" hint="Dùng trong đường dẫn, không dấu.">
          <input value={slug} maxLength={80} onChange={(e) => setSlug(e.target.value)} />
        </Field>
        <Field label="Trạng thái" hint="Ẩn danh mục sẽ ẩn mọi sản phẩm trong đó khỏi cửa hàng.">
          <select value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="ACTIVE">Hiển thị</option>
            <option value="INACTIVE">Ẩn</option>
          </select>
        </Field>
      </div>
      <div className="form-actions">
        <button className="button" disabled={busy}>
          {busy ? "Đang lưu…" : "Lưu danh mục"}
        </button>
        <button type="button" className="button button--ghost" onClick={onCancel} disabled={busy}>
          Hủy
        </button>
      </div>
    </form>
  );
}
