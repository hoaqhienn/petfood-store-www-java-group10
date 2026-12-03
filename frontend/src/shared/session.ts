import { useEffect, useState } from "react";
import { api, ApiError, forgetCsrf } from "./http";

export interface User {
  id: string;
  email: string;
  displayName: string;
  phone: string | null;
  role: "CUSTOMER" | "ADMIN";
  status: string;
  version: number;
}

/** null: khách chưa đăng nhập; undefined: đang kiểm tra. */
export function useMe() {
  const [user, setUser] = useState<User | null | undefined>(undefined);
  useEffect(() => {
    let active = true;
    api
      .get<User>("/me")
      .then((me) => active && setUser(me))
      .catch(() => active && setUser(null));
    return () => {
      active = false;
    };
  }, []);
  return user;
}

export async function login(email: string, password: string) {
  const user = await api.post<User>("/auth/login", { email, password });
  forgetCsrf();
  return user;
}

export async function register(displayName: string, email: string, password: string) {
  return api.post<{ user: User; emailStatus: string }>("/auth/register", {
    displayName,
    email,
    password,
  });
}

export async function logout() {
  try {
    await api.post<void>("/auth/logout");
  } finally {
    forgetCsrf();
  }
}

/** Đường dẫn trang hiện tại để quay lại sau khi đăng nhập. */
export function loginLink(next = window.location.pathname + window.location.search) {
  return "/login?next=" + encodeURIComponent(next);
}

/** Chỉ cho quay lại đường dẫn trong site, tránh chuyển hướng ra ngoài. */
export function safeNext(value: string | null) {
  return value && value.startsWith("/") && !value.startsWith("//") ? value : "/";
}

export function isUnauthorized(error: unknown) {
  return error instanceof ApiError && error.status === 401;
}
