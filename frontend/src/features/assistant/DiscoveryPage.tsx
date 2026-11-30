import { useState } from "react";
import { call } from "../../shared/service";
import { Screen, Resource, useAction } from "../../shared/Screen";
import { formatPrice } from "../../shared/types";
import { FieldsForm } from "../../shared/FieldsForm";
type Hit = { id: string; name: string; price: string };
export function DiscoveryPage() {
  const [mode, setMode] = useState("search"),
    [hits, setHits] = useState<Hit[]>([]),
    [answer, setAnswer] = useState("");
  const a = useAction();
  return (
    <Screen title="Tìm món cho thú cưng">
      <form
        onSubmit={(e) => {
          e.preventDefault();
          const query = String(new FormData(e.currentTarget).get("query"));
          void a.run(async () => {
            setHits([]);
            setAnswer("");
            if (mode === "search") {
              const r = await call<{ items: Hit[] }>(
                "/search/semantic",
                "POST",
                { query },
              );
              setHits(r.items);
              if (!r.items.length) setAnswer("Chưa tìm thấy món phù hợp.");
            } else {
              const r = await call<{ answer: string; products: Hit[] }>(
                "/assistant/messages",
                "POST",
                { message: query },
              );
              setAnswer(r.answer);
              setHits(r.products);
            }
          });
        }}
      >
        <label>
          Chế độ
          <select value={mode} onChange={(e) => setMode(e.target.value)}>
            <option value="search">Tìm theo nhu cầu</option>
            <option value="chat">Hỏi trợ lý</option>
          </select>
        </label>
        <label>
          Nhu cầu của bạn
          <input
            name="query"
            required
            maxLength={mode === "search" ? 300 : 1000}
          />
        </label>
        <button disabled={a.busy}>Gửi</button>
      </form>
      <p role="status">{a.message || answer}</p>
      {hits.map((p) => (
        <article key={p.id}>
          <a href={"/products/" + p.id}>{p.name}</a> · {formatPrice(p.price)}
        </article>
      ))}
      <h2>Gợi ý sản phẩm</h2>
      <Resource<{
        items: { productId: string; name: string; price: string }[];
      }> path="/recommendations">
        {(r) => (
          <>
            {r.items.map((p) => (
              <article key={p.productId}>
                <a href={"/products/" + p.productId}>{p.name}</a> ·{" "}
                {formatPrice(p.price)}
              </article>
            ))}
          </>
        )}
      </Resource>
      <details>
        <summary>Tùy chọn dữ liệu</summary>
        <Resource<Record<string, unknown>> path="/consent">
          {(c) => (
            <FieldsForm
              initial={c}
              fields={[
                {
                  key: "analytics",
                  label: "Cho phép thống kê",
                  type: "checkbox",
                },
                {
                  key: "personalization",
                  label: "Cho phép cá nhân hóa",
                  type: "checkbox",
                },
              ]}
              title="Lưu lựa chọn"
              submit={async (body) => {
                await call("/consent", "PUT", body);
                location.reload();
              }}
            />
          )}
        </Resource>
      </details>
    </Screen>
  );
}
