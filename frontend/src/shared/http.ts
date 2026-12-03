// HTTP client cho mọi API nghiệp vụ ngoài giỏ hàng (giỏ có client riêng trong features/cart).
// Cookie Session đi kèm mọi request; mọi request ghi gửi CSRF token của đúng Session đó.

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
  ) {
    super(message);
  }
}

interface CsrfToken {
  token: string;
  headerName: string;
}

let csrf: Promise<CsrfToken> | null = null;

/**
 * Mở Session bằng đúng một request trước mọi request khác. Nếu trang gửi song song nhiều request khi
 * trình duyệt chưa có cookie, mỗi request sẽ tạo một Session riêng và token CSRF không còn khớp cookie.
 */
export function sessionReady(): Promise<CsrfToken> {
  if (!csrf) {
    csrf = fetch("/api/v1/auth/csrf", { credentials: "same-origin" })
      .then((response) => {
        if (!response.ok) throw new ApiError(response.status, "HTTP_" + response.status, FALLBACK[503]);
        return response.json() as Promise<CsrfToken>;
      })
      .catch((error) => {
        csrf = null;
        throw error instanceof ApiError
          ? error
          : new ApiError(0, "NETWORK", "Không kết nối được máy chủ. Hãy kiểm tra mạng và thử lại.");
      });
  }
  return csrf;
}

const csrfToken = sessionReady;

/** Token cũ hết hiệu lực sau đăng nhập/đăng xuất vì Session đổi. */
export function forgetCsrf() {
  csrf = null;
}

const FALLBACK: Record<number, string> = {
  401: "Bạn cần đăng nhập để tiếp tục.",
  403: "Bạn không có quyền thực hiện thao tác này.",
  404: "Không tìm thấy dữ liệu.",
  429: "Bạn thao tác hơi nhanh. Hãy thử lại sau ít phút.",
  503: "Hệ thống tạm thời chưa sẵn sàng. Hãy thử lại sau.",
};

async function raw<T>(
  method: string,
  path: string,
  body?: unknown,
  headers: Record<string, string> = {},
): Promise<T> {
  // Chờ Session dùng chung; nếu máy chủ lỗi thì để chính request này báo lỗi rõ ràng.
  await sessionReady().catch(() => undefined);
  const controller = new AbortController();
  const timeout = window.setTimeout(() => controller.abort(), 15000);
  let response: Response;
  try {
    response = await fetch("/api/v1" + path, {
      method,
      credentials: "same-origin",
      signal: controller.signal,
      headers: {
        ...(body === undefined ? {} : { "Content-Type": "application/json" }),
        ...headers,
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(
      0,
      "NETWORK",
      "Không kết nối được máy chủ. Hãy kiểm tra mạng và thử lại.",
    );
  } finally {
    window.clearTimeout(timeout);
  }
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    throw new ApiError(
      response.status,
      error.code || "HTTP_" + response.status,
      error.message || FALLBACK[response.status] || "Đã có lỗi xảy ra.",
    );
  }
  if (response.status === 204) return undefined as T;
  return response.json();
}

export const api = {
  get: <T>(path: string, query?: Record<string, string | number | boolean | undefined | null>) => {
    const params = new URLSearchParams();
    for (const [key, value] of Object.entries(query || {})) {
      if (value !== undefined && value !== null && value !== "") params.set(key, String(value));
    }
    const suffix = params.toString();
    return raw<T>("GET", path + (suffix ? "?" + suffix : ""));
  },
  post: <T>(path: string, body?: unknown, headers?: Record<string, string>) =>
    write<T>("POST", path, body, headers),
  put: <T>(path: string, body?: unknown) => write<T>("PUT", path, body),
  patch: <T>(path: string, body?: unknown) => write<T>("PATCH", path, body),
  delete: <T>(path: string) => write<T>("DELETE", path),
};

async function write<T>(
  method: string,
  path: string,
  body?: unknown,
  headers: Record<string, string> = {},
): Promise<T> {
  const token = await csrfToken();
  try {
    return await raw<T>(method, path, body, { ...headers, [token.headerName]: token.token });
  } catch (error) {
    // Session vừa đổi (đăng nhập ở tab khác, hết hạn): lấy token mới đúng một lần rồi thử lại.
    // Spring Security từ chối CSRF bằng 403 không có body (mã HTTP_403), tức là chưa xử lý thao tác.
    // 403 nghiệp vụ (ADMIN_REQUIRED, ACCOUNT_LOCKED...) có mã riêng và không được gửi lại.
    if (error instanceof ApiError && error.code === "HTTP_403") {
      forgetCsrf();
      const fresh = await csrfToken();
      return raw<T>(method, path, body, { ...headers, [fresh.headerName]: fresh.token });
    }
    throw error;
  }
}

export function errorMessage(error: unknown, fallback = "Đã có lỗi xảy ra.") {
  return error instanceof Error && error.message ? error.message : fallback;
}
