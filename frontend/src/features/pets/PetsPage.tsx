import { useState } from "react";
import { call } from "../../shared/service";
import { Resource, Screen, useAction } from "../../shared/Screen";
import { FieldsForm, type Field } from "../../shared/FieldsForm";
const fields: Field[] = [
  { key: "name", label: "Tên thú cưng" },
  { key: "species", label: "Loài", options: ["DOG", "CAT"] },
  {
    key: "weightGrams",
    label: "Cân nặng (g)",
    type: "number",
    min: 1,
    optional: true,
  },
  { key: "preferences", label: "Khẩu vị", optional: true },
];
type Pet = { id: string; name: string; species: string; version: number };
export function PetsPage() {
  const [v, refresh] = useState(0);
  const a = useAction();
  return (
    <Screen title="Thú cưng của tôi">
      <Resource<Pet[]> path="/me/pets" key={v}>
        {(pets) => (
          <>
            <details>
              <summary>Thêm thú cưng</summary>
              <FieldsForm
                fields={fields}
                title="Thêm hồ sơ"
                submit={async (body) => {
                  await call("/me/pets", "POST", body);
                  refresh(v + 1);
                }}
              />
            </details>
            {pets.map((p) => (
              <article key={p.id}>
                <details>
                  <summary>
                    {p.name} · {p.species}
                  </summary>
                  <FieldsForm
                    fields={fields}
                    initial={p}
                    title="Lưu thay đổi"
                    submit={async (body) => {
                      await call("/me/pets/" + p.id, "PATCH", {
                        ...body,
                        version: p.version,
                      });
                      refresh(v + 1);
                    }}
                  />
                  <button
                    disabled={a.busy}
                    onClick={() => {
                      if (confirm("Xóa hồ sơ " + p.name + "?"))
                        void a.run(async () => {
                          await call("/me/pets/" + p.id, "DELETE");
                          refresh(v + 1);
                        });
                    }}
                  >
                    Xóa hồ sơ
                  </button>
                </details>
              </article>
            ))}
          </>
        )}
      </Resource>
      <p role="status">{a.message}</p>
    </Screen>
  );
}
