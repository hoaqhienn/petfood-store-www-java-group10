import { api } from "./http";

// Tracking chỉ ghi khi khách đã đồng ý; backend tự bỏ qua nếu chưa có consent (BR24).
// Lỗi tracking không bao giờ làm hỏng thao tác của khách.

export interface Consent {
  analytics: boolean;
  personalization: boolean;
  policyVersion: string;
  updatedAt: string | null;
}

type EventName =
  | "page_view"
  | "product_view"
  | "search"
  | "add_to_cart"
  | "checkout_start"
  | "recommendation_click";

interface TrackEvent {
  name: EventName;
  productId?: string;
  impressionId?: string;
  metadata?: Record<string, string | number>;
}

export const getConsent = () => api.get<Consent>("/consent");
export const saveConsent = (analytics: boolean, personalization: boolean) =>
  api.put<Consent>("/consent", { analytics, personalization });

function uuid() {
  return crypto.randomUUID ? crypto.randomUUID() : "10000000-1000-4000-8000-100000000000".replace(
    /[018]/g,
    (c) => (Number(c) ^ (crypto.getRandomValues(new Uint8Array(1))[0] & (15 >> (Number(c) / 4)))).toString(16),
  );
}

export function track(event: TrackEvent) {
  const payload = {
    events: [{ ...event, eventId: uuid(), clientTime: new Date().toISOString() }],
  };
  api.post("/events", payload).catch(() => undefined);
}
