import { useEffect, useState } from "react";
import { api } from "../../shared/http";
import { getConsent, saveConsent, track, type Consent } from "../../shared/tracking";
import { formatPrice } from "../../shared/types";
import "./Tracking.css";

/** Banner hỏi đồng ý. Mặc định không thu gì; hai lựa chọn tách riêng (BR24). */
export function ConsentBanner() {
  const [consent, setConsent] = useState<Consent | null>(null);
  const [open, setOpen] = useState(false);
  const [details, setDetails] = useState(false);
  const [analytics, setAnalytics] = useState(false);
  const [personalization, setPersonalization] = useState(false);

  useEffect(() => {
    const reopen = () => {
      setDetails(true);
      setOpen(true);
    };
    window.addEventListener("petfood:consent", reopen);
    getConsent()
      .then((value) => {
        setConsent(value);
        setAnalytics(value.analytics);
        setPersonalization(value.personalization);
        if (!value.updatedAt) setOpen(true);
      })
      .catch(() => undefined);
    return () => window.removeEventListener("petfood:consent", reopen);
  }, []);

  async function save(nextAnalytics: boolean, nextPersonalization: boolean) {
    try {
      const saved = await saveConsent(nextAnalytics, nextPersonalization);
      setConsent(saved);
      setOpen(false);
      window.dispatchEvent(new CustomEvent("petfood:consent-saved"));
    } catch {
      setOpen(false);
    }
  }

  if (!open || !consent) return null;
  return (
    <div className="consent" role="dialog" aria-label="Quyền riêng tư">
      <div>
        <strong>Bạn cho phép PetFood ghi nhận hành vi xem sản phẩm?</strong>
        <p>
          Chúng tôi chỉ ghi khi bạn đồng ý, không lưu email, địa chỉ hay nội dung tìm kiếm. Bạn có thể đổi ý bất kỳ lúc nào
          ở chân trang; khi rút lại, dữ liệu đã thu sẽ bị xóa.
        </p>
        {details && (
          <div className="consent-options">
            <label>
              <input type="checkbox" checked={analytics} onChange={(e) => setAnalytics(e.target.checked)} />
              Thống kê ẩn danh để cải thiện cửa hàng
            </label>
            <label>
              <input type="checkbox" checked={personalization} onChange={(e) => setPersonalization(e.target.checked)} />
              Gợi ý sản phẩm theo sản phẩm bạn đã xem và hồ sơ thú cưng
            </label>
          </div>
        )}
      </div>
      <div className="consent-actions">
        {details ? (
          <button className="button" onClick={() => void save(analytics, personalization)}>
            Lưu lựa chọn
          </button>
        ) : (
          <>
            <button className="button" onClick={() => void save(true, true)}>
              Đồng ý
            </button>
            <button className="button button--ghost" onClick={() => setDetails(true)}>
              Tùy chọn
            </button>
          </>
        )}
        <button className="button button--ghost" onClick={() => void save(false, false)}>
          Từ chối
        </button>
      </div>
    </div>
  );
}

export function openConsentSettings() {
  window.dispatchEvent(new CustomEvent("petfood:consent"));
}

interface Recommendation {
  impressionId: string;
  productId: string;
  name: string;
  price: string;
  availableStock: number;
  link: string;
  reason: string;
}

export function Recommendations() {
  const [data, setData] = useState<{ personalized: boolean; items: Recommendation[] } | null>(null);

  useEffect(() => {
    const load = () =>
      api
        .get<{ personalized: boolean; items: Recommendation[] }>("/recommendations", { limit: 4 })
        .then(setData)
        .catch(() => setData(null));
    load();
    window.addEventListener("petfood:consent-saved", load);
    return () => window.removeEventListener("petfood:consent-saved", load);
  }, []);

  if (!data || data.items.length === 0) return null;
  return (
    <section className="recommendations">
      <div className="section-title">
        <div>
          <span className="eyebrow">{data.personalized ? "DÀNH RIÊNG CHO BẠN" : "ĐƯỢC YÊU THÍCH"}</span>
          <h2>{data.personalized ? "Gợi ý cho bé nhà bạn" : "Món bán chạy"}</h2>
        </div>
      </div>
      <div className="recommendation-grid">
        {data.items.map((item) => (
          <a
            key={item.impressionId}
            className="recommendation"
            href={item.link + "?source=api"}
            onClick={() => track({ name: "recommendation_click", impressionId: item.impressionId })}
          >
            <strong>{item.name}</strong>
            <span className="price">{formatPrice(item.price)}</span>
            <small>{item.reason}</small>
          </a>
        ))}
      </div>
    </section>
  );
}
