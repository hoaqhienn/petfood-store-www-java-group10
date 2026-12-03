import type { ReactNode } from "react";
import "./ui.css";

export function PageHead({
  eyebrow,
  title,
  children,
}: {
  eyebrow: string;
  title: string;
  children?: ReactNode;
}) {
  return (
    <div className="page-head">
      <div>
        <span className="eyebrow">{eyebrow}</span>
        <h1>{title}</h1>
      </div>
      {children && <div className="page-head-actions">{children}</div>}
    </div>
  );
}

export function Alert({ kind = "error", children }: { kind?: "error" | "info" | "success"; children: ReactNode }) {
  if (!children) return null;
  return (
    <div className={"alert alert--" + kind} role={kind === "error" ? "alert" : "status"}>
      {children}
    </div>
  );
}

export function Loading({ text = "Đang tải…" }: { text?: string }) {
  return (
    <p className="loading" role="status">
      <span className="spinner" aria-hidden="true" /> {text}
    </p>
  );
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="empty-state">
      <h2>{title}</h2>
      {children}
    </div>
  );
}

export function Field({
  label,
  hint,
  error,
  children,
}: {
  label: string;
  hint?: string;
  error?: string;
  children: ReactNode;
}) {
  return (
    <label className={"field" + (error ? " field--error" : "")}>
      <span>{label}</span>
      {children}
      {hint && !error && <small>{hint}</small>}
      {error && <small role="alert">{error}</small>}
    </label>
  );
}

export function Badge({ tone = "neutral", children }: { tone?: string; children: ReactNode }) {
  return <span className={"badge badge--" + tone}>{children}</span>;
}

export const STATUS_TONE: Record<string, string> = {
  PENDING: "warn",
  CONFIRMED: "info",
  SHIPPING: "info",
  COMPLETED: "ok",
  CANCELLED: "muted",
  ACTIVE: "ok",
  INACTIVE: "muted",
  LOCKED: "danger",
  SENT: "ok",
  FAILED: "danger",
  PAID: "ok",
  UNPAID: "warn",
};

export function Pager({
  page,
  totalPages,
  onPage,
}: {
  page: number;
  totalPages: number;
  onPage: (page: number) => void;
}) {
  if (totalPages <= 1) return null;
  return (
    <nav className="pager" aria-label="Phân trang">
      <button className="button button--ghost" disabled={page <= 0} onClick={() => onPage(page - 1)}>
        Trang trước
      </button>
      <span>
        Trang {page + 1} / {totalPages}
      </span>
      <button
        className="button button--ghost"
        disabled={page + 1 >= totalPages}
        onClick={() => onPage(page + 1)}
      >
        Trang sau
      </button>
    </nav>
  );
}
