export class ServiceError extends Error {
  constructor(
    public status: number,
    message: string,
  ) {
    super(message);
  }
}
export async function call<T>(
  path: string,
  method = "GET",
  body?: unknown,
  headers: Record<string, string> = {},
): Promise<T> {
  if (method !== "GET") {
    const csrf = await call<{ headerName: string; token: string }>(
      "/auth/csrf",
    );
    headers = { ...headers, [csrf.headerName]: csrf.token };
  }
  const res = await fetch("/api/v1" + path, {
    method,
    credentials: "same-origin",
    headers: {
      ...headers,
      ...(body === undefined ? {} : { "Content-Type": "application/json" }),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: AbortSignal.timeout(15000),
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({}));
    throw new ServiceError(
      res.status,
      err.message ||
        (res.status === 401
          ? "Vui lòng đăng nhập."
          : res.status === 403
            ? "Bạn chưa có quyền thực hiện thao tác này."
            : "Không thể kết nối dịch vụ."),
    );
  }
  if (res.status === 204) return undefined as T;
  const data = await res.text();
  return (data ? JSON.parse(data) : undefined) as T;
}
export interface Member {
  id: string;
  displayName: string;
  email: string;
  role: string;
}
export interface Page<T> {
  items: T[];
  page: number;
  totalPages: number;
}
