import { useEffect, useState, type ReactNode } from "react";
import { call, ServiceError } from "./service";
import "./Screen.css";
export function Screen({
  title,
  children,
}: {
  title: string;
  children: ReactNode;
}) {
  return (
    <section className="service-screen">
      <h1>{title}</h1>
      {children}
    </section>
  );
}
export function Resource<T>({
  path,
  children,
}: {
  path: string;
  children: (data: T) => ReactNode;
}) {
  const [attempt, retry] = useState(0),
    [data, setData] = useState<T>(),
    [error, setError] = useState<Error>();
  useEffect(() => {
    let active = true;
    setData(undefined);
    setError(undefined);
    call<T>(path)
      .then((x) => {
        if (active) setData(x);
      })
      .catch((e) => {
        if (active) setError(e);
      });
    return () => {
      active = false;
    };
  }, [path, attempt]);
  if (error)
    return (
      <div role="alert">
        {error.message}{" "}
        {error instanceof ServiceError && [401, 403].includes(error.status) && (
          <a href="/account">Đến tài khoản</a>
        )}{" "}
        <button onClick={() => retry(attempt + 1)}>Tải lại</button>
      </div>
    );
  return data === undefined ? (
    <p role="status">Đang tải…</p>
  ) : (
    <>{children(data)}</>
  );
}
export function useAction() {
  const [busy, setBusy] = useState(false),
    [message, notice] = useState("");
  async function run(fn: () => Promise<void>) {
    if (busy) return;
    setBusy(true);
    notice("");
    try {
      await fn();
    } catch (e) {
      notice(e instanceof Error ? e.message : "Thao tác thất bại.");
    } finally {
      setBusy(false);
    }
  }
  return { busy, message, notice, run };
}
