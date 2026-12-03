import { useEffect, useRef, useState, type FormEvent } from "react";
import { api, ApiError, errorMessage } from "../../shared/http";
import { useMe } from "../../shared/session";
import { formatPrice } from "../../shared/types";
import { Alert, PageHead } from "../../shared/ui";
import type { Pet } from "../pets/PetsPage";
import "./Assistant.css";

interface Suggestion {
  id: string;
  name: string;
  price: string;
  availableStock: number;
  link: string;
  reason: string | null;
}

interface Reply {
  answer: string;
  needsClarification: boolean;
  products: Suggestion[];
  fallback: boolean;
}

interface Turn {
  role: "user" | "assistant";
  text: string;
  reply?: Reply;
}

const EXAMPLES = [
  "Mèo nhà mình 2 tuổi, kén ăn, thích vị cá. Nên chọn gì dưới 200 nghìn?",
  "Chó con 4 tháng nên ăn hạt gì?",
  "Bánh thưởng nào dùng được cho cả chó và mèo?",
];

export function AssistantPage() {
  const user = useMe();
  const [pets, setPets] = useState<Pet[]>([]);
  const [petId, setPetId] = useState(new URLSearchParams(window.location.search).get("petId") || "");
  const [species, setSpecies] = useState("");
  const [maxPrice, setMaxPrice] = useState("");
  const [message, setMessage] = useState("");
  const [turns, setTurns] = useState<Turn[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const end = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (user) api.get<Pet[]>("/me/pets").then(setPets).catch(() => setPets([]));
  }, [user]);

  useEffect(() => {
    end.current?.scrollIntoView({ behavior: "smooth", block: "end" });
  }, [turns]);

  async function ask(text: string) {
    const question = text.trim();
    if (!question || busy) return;
    setError("");
    setBusy(true);
    setMessage("");
    setTurns((t) => [...t, { role: "user", text: question }]);
    try {
      const reply = await api.post<Reply>("/assistant/messages", {
        message: question,
        petId: petId || undefined,
        species: !petId && species ? species : undefined,
        maxPrice: maxPrice.trim() ? maxPrice.replace(/\D/g, "") : undefined,
      });
      setTurns((t) => [...t, { role: "assistant", text: reply.answer, reply }]);
    } catch (e) {
      setError(
        e instanceof ApiError && e.code === "QUOTA_EXCEEDED"
          ? "Bạn hỏi hơi nhanh. Hãy chờ một phút rồi hỏi tiếp nhé."
          : e instanceof ApiError && e.code === "PET_NOT_FOUND"
            ? "Không dùng được hồ sơ thú cưng này. Hãy chọn lại."
            : errorMessage(e, "Trợ lý chưa trả lời được."),
      );
    } finally {
      setBusy(false);
    }
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    void ask(message);
  }

  return (
    <section>
      <PageHead eyebrow="TƯ VẤN DINH DƯỠNG" title="Trợ lý chọn món cho bé" />
      <div className="assistant-layout">
        <aside className="panel assistant-options">
          <h2>Thông tin để gợi ý</h2>
          {user && pets.length > 0 ? (
            <label className="field">
              <span>Thú cưng của bạn</span>
              <select value={petId} onChange={(e) => setPetId(e.target.value)}>
                <option value="">Không chọn</option>
                {pets.map((pet) => (
                  <option key={pet.id} value={pet.id}>
                    {pet.name} ({pet.species === "DOG" ? "chó" : "mèo"})
                  </option>
                ))}
              </select>
            </label>
          ) : user ? (
            <p className="small muted">
              <a className="link" href="/pets">
                Thêm hồ sơ thú cưng
              </a>{" "}
              để gợi ý đúng loài và độ tuổi.
            </p>
          ) : (
            <p className="small muted">
              <a className="link" href="/login?next=/assistant">
                Đăng nhập
              </a>{" "}
              để dùng hồ sơ thú cưng của bạn.
            </p>
          )}
          {!petId && (
            <label className="field">
              <span>Loài</span>
              <select value={species} onChange={(e) => setSpecies(e.target.value)}>
                <option value="">Chưa chọn</option>
                <option value="DOG">Chó</option>
                <option value="CAT">Mèo</option>
              </select>
            </label>
          )}
          <label className="field">
            <span>Ngân sách tối đa (đồng)</span>
            <input inputMode="numeric" placeholder="Ví dụ: 200000" value={maxPrice} onChange={(e) => setMaxPrice(e.target.value)} />
          </label>
          <p className="small muted">
            Trợ lý chỉ gợi ý sản phẩm đang bán trong cửa hàng và không thay thế ý kiến bác sĩ thú y.
          </p>
        </aside>

        <div className="panel chat">
          <div className="chat-log" aria-live="polite">
            {turns.length === 0 && (
              <div className="chat-welcome">
                <p>Xin chào! Hãy kể về bé nhà bạn: loài, tuổi, khẩu vị, ngân sách… Mình sẽ gợi ý tối đa 3 món phù hợp.</p>
                <div className="chat-examples">
                  {EXAMPLES.map((example) => (
                    <button key={example} className="chip" onClick={() => void ask(example)} disabled={busy}>
                      {example}
                    </button>
                  ))}
                </div>
              </div>
            )}
            {turns.map((turn, index) => (
              <div key={index} className={"bubble bubble--" + turn.role}>
                <p>{turn.text}</p>
                {turn.reply && turn.reply.products.length > 0 && (
                  <div className="suggestions">
                    {turn.reply.products.map((product) => (
                      <a key={product.id} className="suggestion" href={product.link + "?source=api"}>
                        <strong>{product.name}</strong>
                        <span className="price">{formatPrice(product.price)}</span>
                        <span className={product.availableStock > 0 ? "small" : "small out"}>
                          {product.availableStock > 0 ? "Còn hàng" : "Hết hàng"}
                        </span>
                        {product.reason && <span className="small muted">{product.reason}</span>}
                      </a>
                    ))}
                  </div>
                )}
              </div>
            ))}
            {busy && <div className="bubble bubble--assistant typing">Đang tìm món phù hợp…</div>}
            <div ref={end} />
          </div>
          <Alert>{error}</Alert>
          <form className="chat-input" onSubmit={submit}>
            <textarea
              aria-label="Câu hỏi cho trợ lý"
              placeholder="Hỏi về thức ăn cho bé…"
              maxLength={1000}
              value={message}
              onChange={(e) => setMessage(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter" && !e.shiftKey) {
                  e.preventDefault();
                  void ask(message);
                }
              }}
            />
            <button className="button" disabled={busy || !message.trim()}>
              Gửi
            </button>
          </form>
        </div>
      </div>
    </section>
  );
}
