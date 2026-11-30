import { call } from "../../shared/service";
import { FieldsForm, type Field } from "../../shared/FieldsForm";
export type Row = Record<string, unknown>;
const status: Field = {
  key: "status",
  label: "Trạng thái",
  options: ["ACTIVE", "INACTIVE"],
};
const catalogs: Record<string, Field[]> = {
  categories: [
    { key: "name", label: "Tên danh mục" },
    { key: "slug", label: "Tên đường dẫn" },
    status,
  ],
  products: [
    { key: "sku", label: "SKU" },
    { key: "name", label: "Tên sản phẩm" },
    { key: "categoryId", label: "Mã danh mục" },
    { key: "brand", label: "Thương hiệu" },
    { key: "description", label: "Mô tả" },
    { key: "imageUrl", label: "Đường dẫn ảnh", type: "image" },
    { key: "weightGrams", label: "Khối lượng (g)", type: "number", min: 1 },
    { key: "price", label: "Giá (VND)" },
    { key: "species", label: "Loài", options: ["DOG", "CAT", "BOTH"] },
    {
      key: "lifeStage",
      label: "Độ tuổi",
      options: ["ADULT", "JUNIOR", "SENIOR", "ALL"],
    },
    status,
  ],
  users: [
    { key: "displayName", label: "Tên hiển thị" },
    { key: "phone", label: "Điện thoại", optional: true },
    { key: "status", label: "Trạng thái", options: ["ACTIVE", "LOCKED"] },
  ],
};
export function AdminForms({
  group,
  row,
  done,
}: {
  group: string;
  row?: Row;
  done: () => void;
}) {
  const base = "/admin/" + group + (row ? "/" + row.id : "");
  const fields = catalogs[group];
  if (!fields) return null;
  return (
    <>
      <FieldsForm
        initial={row}
        fields={
          group === "products" && !row
            ? [
                ...fields,
                {
                  key: "initialStock",
                  label: "Tồn ban đầu",
                  type: "number",
                  min: 0,
                },
              ]
            : fields
        }
        title={row ? "Lưu thay đổi" : "Tạo mới"}
        submit={async (values) => {
          await call(
            base,
            row ? "PATCH" : "POST",
            row ? { ...values, version: row.version } : values,
          );
          done();
        }}
      />
      {group === "products" && row && (
        <FieldsForm
          fields={[
            { key: "delta", label: "Chênh lệch tồn kho", type: "number" },
            { key: "reason", label: "Lý do điều chỉnh" },
          ]}
          title="Điều chỉnh tồn"
          submit={async (v) => {
            await call(base + "/stock-adjustments", "POST", {
              ...v,
              version: row.version,
            });
            done();
          }}
        />
      )}
    </>
  );
}
