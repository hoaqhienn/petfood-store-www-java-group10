import { call } from "../../shared/service";
import { Resource } from "../../shared/Screen";
import { FieldsForm } from "../../shared/FieldsForm";
import { formatPrice } from "../../shared/types";
const next: Record<string, string[]> = {
  PENDING: ["CONFIRMED", "CANCELLED"],
  CONFIRMED: ["SHIPPING", "CANCELLED"],
  SHIPPING: ["COMPLETED"],
};
type Detail = {
  status: string;
  grandTotal: string;
  version: number;
  items: { productId: string; name: string; quantity: number }[];
};
export function AdminOrder({ id, done }: { id: string; done: () => void }) {
  const base = "/admin/orders/" + id;
  return (
    <Resource<Detail> path={base}>
      {(o) => (
        <>
          <p>
            {o.status} · {formatPrice(o.grandTotal)}
          </p>
          {o.items.map((i) => (
            <article key={i.productId}>
              {i.name} × {i.quantity}
              {["PENDING", "CONFIRMED"].includes(o.status) && (
                <FieldsForm
                  title="Sửa số lượng"
                  initial={{ quantity: i.quantity }}
                  fields={[
                    {
                      key: "quantity",
                      label: "Số lượng",
                      type: "number",
                      min: 1,
                    },
                    { key: "reason", label: "Lý do" },
                  ]}
                  submit={async (v) => {
                    await call(base + "/items/" + i.productId, "PATCH", {
                      ...v,
                      version: o.version,
                    });
                    done();
                  }}
                />
              )}
            </article>
          ))}
          {next[o.status] && (
            <FieldsForm
              title="Cập nhật trạng thái"
              fields={[
                {
                  key: "toStatus",
                  label: "Trạng thái mới",
                  options: next[o.status],
                },
                { key: "reason", label: "Lý do" },
                ...(o.status === "SHIPPING"
                  ? [
                      {
                        key: "codReceived",
                        label: "Đã thu tiền COD",
                        type: "checkbox" as const,
                      },
                    ]
                  : []),
              ]}
              submit={async (v) => {
                await call(base + "/transitions", "POST", {
                  ...v,
                  version: o.version,
                });
                done();
              }}
            />
          )}
        </>
      )}
    </Resource>
  );
}
