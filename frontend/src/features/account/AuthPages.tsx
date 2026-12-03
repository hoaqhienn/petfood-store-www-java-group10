import { useState, type FormEvent } from "react";
import { ApiError, errorMessage } from "../../shared/http";
import { login, register, safeNext } from "../../shared/session";
import { Alert, Field } from "../../shared/ui";

const next = () => safeNext(new URLSearchParams(window.location.search).get("next"));
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function LoginPage() {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const registered = new URLSearchParams(window.location.search).get("registered") === "1";

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError("");
    setBusy(true);
    try {
      await login(email.trim(), password);
      // Tải lại trang đích để mọi thành phần đọc Session mới (giỏ hàng được giữ nguyên).
      window.location.assign(next());
    } catch (e) {
      setError(
        e instanceof ApiError && e.status === 401
          ? "Email hoặc mật khẩu chưa đúng."
          : e instanceof ApiError && e.status === 403 && e.code === "ACCOUNT_LOCKED"
            ? "Tài khoản đã bị khóa. Hãy liên hệ cửa hàng."
            : e instanceof ApiError && e.status === 403
              ? "Bạn đang đăng nhập sẵn. Hãy tải lại trang."
              : errorMessage(e),
      );
      setBusy(false);
    }
  }

  return (
    <section className="panel narrow">
      <span className="eyebrow">CHÀO MỪNG TRỞ LẠI</span>
      <h1>Đăng nhập</h1>
      {registered && <Alert kind="success">Đăng ký thành công. Mời bạn đăng nhập.</Alert>}
      <Alert>{error}</Alert>
      <form onSubmit={submit} className="stack-form">
        <Field label="Email">
          <input
            type="email"
            autoComplete="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </Field>
        <Field label="Mật khẩu">
          <input
            type="password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </Field>
        <button className="button" disabled={busy}>
          {busy ? "Đang đăng nhập…" : "Đăng nhập"}
        </button>
      </form>
      <p className="auth-switch">
        Chưa có tài khoản?{" "}
        <a href={"/register?next=" + encodeURIComponent(next())}>Đăng ký ngay</a>
      </p>
    </section>
  );
}

export function RegisterPage() {
  const [form, setForm] = useState({ displayName: "", email: "", password: "", confirm: "" });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) =>
    setForm({ ...form, [key]: e.target.value });

  function validate() {
    const found: Record<string, string> = {};
    if (!form.displayName.trim()) found.displayName = "Hãy nhập tên hiển thị.";
    else if (form.displayName.trim().length > 120) found.displayName = "Tối đa 120 ký tự.";
    if (!EMAIL.test(form.email.trim())) found.email = "Email chưa đúng định dạng.";
    if (form.password.length < 8 || form.password.length > 64) found.password = "Mật khẩu cần 8–64 ký tự.";
    if (form.confirm !== form.password) found.confirm = "Hai lần nhập mật khẩu chưa khớp.";
    setErrors(found);
    return Object.keys(found).length === 0;
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError("");
    if (!validate()) return;
    setBusy(true);
    try {
      await register(form.displayName.trim(), form.email.trim(), form.password);
      window.location.assign("/login?registered=1&next=" + encodeURIComponent(next()));
    } catch (e) {
      setError(
        e instanceof ApiError && e.code === "EMAIL_EXISTS"
          ? "Email này đã được đăng ký. Hãy đăng nhập."
          : errorMessage(e),
      );
      setBusy(false);
    }
  }

  return (
    <section className="panel narrow">
      <span className="eyebrow">TẠO TÀI KHOẢN</span>
      <h1>Đăng ký</h1>
      <p className="muted">Đăng ký để đặt hàng COD, theo dõi đơn và lưu hồ sơ thú cưng.</p>
      <Alert>{error}</Alert>
      <form onSubmit={submit} className="stack-form" noValidate>
        <Field label="Tên hiển thị" error={errors.displayName}>
          <input autoComplete="name" value={form.displayName} onChange={set("displayName")} />
        </Field>
        <Field label="Email" error={errors.email}>
          <input type="email" autoComplete="email" value={form.email} onChange={set("email")} />
        </Field>
        <Field label="Mật khẩu" hint="8–64 ký tự." error={errors.password}>
          <input type="password" autoComplete="new-password" value={form.password} onChange={set("password")} />
        </Field>
        <Field label="Nhập lại mật khẩu" error={errors.confirm}>
          <input type="password" autoComplete="new-password" value={form.confirm} onChange={set("confirm")} />
        </Field>
        <button className="button" disabled={busy}>
          {busy ? "Đang tạo tài khoản…" : "Tạo tài khoản"}
        </button>
      </form>
      <p className="auth-switch">
        Đã có tài khoản? <a href={"/login?next=" + encodeURIComponent(next())}>Đăng nhập</a>
      </p>
    </section>
  );
}
