import { useAction } from "./Screen";
import { useState } from "react";
export interface Field {
  key: string;
  label: string;
  options?: string[];
  type?: "number" | "checkbox" | "date" | "image";
  optional?: boolean;
  min?: number;
}

function ImageUrlInput({ name, initial }: { name: string; initial: string }) {
  const [url, setUrl] = useState(initial);
  const [failed, setFailed] = useState("");
  const preview = url.trim();
  return (
    <>
      <input
        name={name}
        value={url}
        onChange={(event) => setUrl(event.target.value)}
        placeholder="/images/hat-ga.jpg"
        maxLength={500}
      />
      {/^(https?:\/\/|\/)[^\s]+$/.test(preview) &&
        (failed === preview ? (
          <small>Không tải được ảnh từ đường dẫn này.</small>
        ) : (
          <img
            src={preview}
            alt="Ảnh sản phẩm xem trước"
            width={120}
            onError={() => setFailed(preview)}
          />
        ))}
    </>
  );
}
export function FieldsForm({
  fields,
  initial = {},
  submit,
  title,
}: {
  fields: Field[];
  initial?: Record<string, unknown>;
  submit: (v: Record<string, unknown>) => Promise<void>;
  title: string;
}) {
  const a = useAction();
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        const data = new FormData(e.currentTarget);
        const values: Record<string, unknown> = {};
        for (const f of fields) {
          const v = data.get(f.key);
          if (f.type === "checkbox") values[f.key] = v === "on";
          else if (f.type === "image") values[f.key] = String(v ?? "").trim();
          else if (v !== null && (v !== "" || !f.optional))
            values[f.key] = f.type === "number" ? Number(v) : v;
        }
        void a.run(async () => {
          await submit(values);
          a.notice("Đã lưu.");
        });
      }}
    >
      {fields.map((f) => (
        <label key={f.key}>
          {f.label}
          {f.options ? (
            <select
              name={f.key}
              defaultValue={String(initial[f.key] ?? f.options[0])}
            >
              {f.options.map((o) => (
                <option key={o}>{o}</option>
              ))}
            </select>
          ) : f.type === "checkbox" ? (
            <input
              type="checkbox"
              name={f.key}
              defaultChecked={Boolean(initial[f.key])}
            />
          ) : f.type === "image" ? (
            <ImageUrlInput
              name={f.key}
              initial={String(initial[f.key] ?? "")}
            />
          ) : (
            <input
              name={f.key}
              required={!f.optional}
              type={f.type || "text"}
              min={f.min}
              defaultValue={String(initial[f.key] ?? "")}
            />
          )}
        </label>
      ))}
      <button disabled={a.busy}>{title}</button>
      <span role="status">{a.message}</span>
    </form>
  );
}
