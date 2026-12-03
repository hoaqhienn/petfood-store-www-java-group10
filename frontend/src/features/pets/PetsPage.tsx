import { useEffect, useState, type FormEvent } from "react";
import { api, ApiError, errorMessage } from "../../shared/http";
import { formatDate, label, SPECIES } from "../../shared/labels";
import { isUnauthorized, loginLink } from "../../shared/session";
import { Alert, Empty, Field, Loading, PageHead } from "../../shared/ui";
import "./Pets.css";

export interface Pet {
  id: string;
  name: string;
  species: "DOG" | "CAT";
  birthDate: string | null;
  estimatedAgeMonths: number | null;
  weightGrams: number | null;
  preferences: string | null;
  version: number;
}

interface Draft {
  name: string;
  species: string;
  birthDate: string;
  estimatedAgeMonths: string;
  weightKg: string;
  preferences: string;
}

const blank: Draft = { name: "", species: "CAT", birthDate: "", estimatedAgeMonths: "", weightKg: "", preferences: "" };

function toDraft(pet: Pet): Draft {
  return {
    name: pet.name,
    species: pet.species,
    birthDate: pet.birthDate || "",
    estimatedAgeMonths: pet.estimatedAgeMonths === null ? "" : String(pet.estimatedAgeMonths),
    weightKg: pet.weightGrams === null ? "" : String(pet.weightGrams / 1000),
    preferences: pet.preferences || "",
  };
}

export function age(pet: Pet) {
  let months = pet.estimatedAgeMonths;
  if (pet.birthDate) {
    const born = new Date(pet.birthDate + "T00:00:00");
    const now = new Date();
    months = (now.getFullYear() - born.getFullYear()) * 12 + now.getMonth() - born.getMonth();
  }
  if (months === null || months === undefined) return "Chưa rõ tuổi";
  return months < 12 ? `${months} tháng` : `${Math.floor(months / 12)} tuổi${months % 12 ? ` ${months % 12} tháng` : ""}`;
}

export function PetsPage() {
  const [pets, setPets] = useState<Pet[] | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [editing, setEditing] = useState<Pet | "new" | null>(null);

  function load() {
    api
      .get<Pet[]>("/me/pets")
      .then(setPets)
      .catch((e) => {
        if (isUnauthorized(e)) window.location.replace(loginLink());
        else setError(errorMessage(e));
      });
  }
  useEffect(load, []);

  async function remove(pet: Pet) {
    if (!window.confirm(`Xóa hồ sơ của ${pet.name}? Đơn hàng đã đặt không bị ảnh hưởng.`)) return;
    try {
      await api.delete("/me/pets/" + pet.id);
      setNotice(`Đã xóa hồ sơ ${pet.name}.`);
      load();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <section>
      <PageHead eyebrow="TÀI KHOẢN" title="Thú cưng của tôi">
        {editing === null && (
          <button className="button" onClick={() => setEditing("new")}>
            + Thêm thú cưng
          </button>
        )}
      </PageHead>
      <p className="muted">
        Hồ sơ giúp trợ lý gợi ý món hợp loài và độ tuổi. Không bắt buộc để mua hàng.
      </p>
      <Alert kind="success">{notice}</Alert>
      <Alert>{error}</Alert>
      {editing !== null && (
        <PetForm
          pet={editing === "new" ? null : editing}
          onDone={(message) => {
            setEditing(null);
            setNotice(message);
            load();
          }}
          onCancel={() => setEditing(null)}
        />
      )}
      {!pets ? (
        !error && <Loading />
      ) : pets.length === 0 ? (
        editing === null && (
          <div className="panel">
            <Empty title="Chưa có hồ sơ thú cưng">
              <p>Thêm bé nhà bạn để nhận gợi ý thức ăn phù hợp hơn.</p>
            </Empty>
          </div>
        )
      ) : (
        <div className="pet-grid">
          {pets.map((pet) => (
            <article className="panel pet-card" key={pet.id}>
              <div className="pet-avatar" aria-hidden="true">
                {pet.species === "DOG" ? "🐶" : "🐱"}
              </div>
              <h2>{pet.name}</h2>
              <p className="muted">
                {label(SPECIES, pet.species)} · {age(pet)}
                {pet.weightGrams ? ` · ${(pet.weightGrams / 1000).toLocaleString("vi")} kg` : ""}
              </p>
              {pet.birthDate && <p className="small">Sinh ngày {formatDate(pet.birthDate)}</p>}
              {pet.preferences && <p className="small">Sở thích: {pet.preferences}</p>}
              <div className="form-actions">
                <a className="button button--small" href={"/assistant?petId=" + pet.id}>
                  Hỏi trợ lý cho {pet.name}
                </a>
                <button className="button button--ghost button--small" onClick={() => setEditing(pet)}>
                  Sửa
                </button>
                <button className="text-button" onClick={() => void remove(pet)}>
                  Xóa
                </button>
              </div>
            </article>
          ))}
        </div>
      )}
    </section>
  );
}

function PetForm({
  pet,
  onDone,
  onCancel,
}: {
  pet: Pet | null;
  onDone: (message: string) => void;
  onCancel: () => void;
}) {
  const [draft, setDraft] = useState<Draft>(pet ? toDraft(pet) : blank);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const set = (key: keyof Draft) => (e: { target: { value: string } }) => setDraft({ ...draft, [key]: e.target.value });

  function payload() {
    const found: Record<string, string> = {};
    const name = draft.name.trim();
    if (!name || name.length > 60) found.name = "Tên cần 1–60 ký tự.";
    const months = draft.estimatedAgeMonths.trim() === "" ? null : Number(draft.estimatedAgeMonths);
    if (months !== null && (!Number.isInteger(months) || months < 0 || months > 360)) {
      found.estimatedAgeMonths = "Nhập số tháng nguyên từ 0 đến 360.";
    }
    const weight = draft.weightKg.trim() === "" ? null : Math.round(Number(draft.weightKg.replace(",", ".")) * 1000);
    if (weight !== null && (!Number.isFinite(weight) || weight < 1 || weight > 200000)) {
      found.weightKg = "Cân nặng từ 0,001 đến 200 kg.";
    }
    if (draft.birthDate && draft.birthDate > new Date().toISOString().slice(0, 10)) {
      found.birthDate = "Ngày sinh không thể ở tương lai.";
    }
    if (draft.preferences.length > 500) found.preferences = "Tối đa 500 ký tự.";
    setErrors(found);
    if (Object.keys(found).length) return null;
    return {
      name,
      species: draft.species,
      birthDate: draft.birthDate || null,
      estimatedAgeMonths: months,
      weightGrams: weight,
      preferences: draft.preferences.trim() || null,
    };
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const body = payload();
    if (!body) return;
    setBusy(true);
    setError("");
    try {
      if (pet) await api.patch("/me/pets/" + pet.id, { ...body, version: pet.version });
      else await api.post("/me/pets", body);
      onDone(pet ? `Đã cập nhật hồ sơ ${body.name}.` : `Đã thêm ${body.name}.`);
    } catch (e) {
      setError(
        e instanceof ApiError && e.code === "VERSION_CONFLICT"
          ? "Hồ sơ vừa được sửa ở nơi khác. Hãy đóng và mở lại để sửa tiếp."
          : errorMessage(e),
      );
      setBusy(false);
    }
  }

  return (
    <form className="panel pet-form" onSubmit={submit} noValidate>
      <h2>{pet ? "Sửa hồ sơ " + pet.name : "Thêm thú cưng"}</h2>
      <Alert>{error}</Alert>
      <div className="form-grid">
        <Field label="Tên" error={errors.name}>
          <input value={draft.name} onChange={set("name")} maxLength={60} />
        </Field>
        <Field label="Loài">
          <select value={draft.species} onChange={set("species")}>
            <option value="CAT">Mèo</option>
            <option value="DOG">Chó</option>
          </select>
        </Field>
        <Field label="Ngày sinh" hint="Không bắt buộc." error={errors.birthDate}>
          <input type="date" value={draft.birthDate} onChange={set("birthDate")} />
        </Field>
        <Field label="Tuổi ước lượng (tháng)" hint="Dùng khi không biết ngày sinh." error={errors.estimatedAgeMonths}>
          <input inputMode="numeric" value={draft.estimatedAgeMonths} onChange={set("estimatedAgeMonths")} />
        </Field>
        <Field label="Cân nặng (kg)" hint="Không bắt buộc." error={errors.weightKg}>
          <input inputMode="decimal" value={draft.weightKg} onChange={set("weightKg")} />
        </Field>
        <Field label="Sở thích, khẩu vị" error={errors.preferences}>
          <input value={draft.preferences} onChange={set("preferences")} placeholder="Ví dụ: thích vị cá, kén ăn" />
        </Field>
      </div>
      <div className="form-actions">
        <button className="button" disabled={busy}>
          {busy ? "Đang lưu…" : "Lưu hồ sơ"}
        </button>
        <button type="button" className="button button--ghost" onClick={onCancel} disabled={busy}>
          Hủy
        </button>
      </div>
    </form>
  );
}
