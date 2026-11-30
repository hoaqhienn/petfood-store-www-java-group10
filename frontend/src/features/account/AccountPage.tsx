import { useEffect, useState } from "react";
import { call, ServiceError, type Member } from "../../shared/service";
import { Screen, useAction } from "../../shared/Screen";
export function AccountPage() {
  const [member, setMember] = useState<Member | null>(),
    [register, setRegister] = useState(false);
  const a = useAction();
  useEffect(() => {
    call<Member>("/me")
      .then(setMember)
      .catch((e) => {
        if (e instanceof ServiceError && e.status === 401) setMember(null);
        else a.notice(e.message);
      });
  }, []);
  return (
    <Screen title="Tài khoản">
      {member ? (
        <>
          <p>
            {member.displayName} · {member.email}
          </p>
          <nav>
            <a href="/orders">Đơn của tôi</a>
            <a href="/pets">Thú cưng</a>
            {member.role === "ADMIN" && <a href="/admin">Quản trị</a>}
          </nav>
          <button
            disabled={a.busy}
            onClick={() =>
              a.run(async () => {
                await call("/auth/logout", "POST");
                location.assign("/");
              })
            }
          >
            Đăng xuất
          </button>
        </>
      ) : member === null ? (
        <>
          <h2>{register ? "Tạo tài khoản" : "Đăng nhập"}</h2>
          <form
            key={String(register)}
            onSubmit={(e) => {
              e.preventDefault();
              const fields = Object.fromEntries(new FormData(e.currentTarget));
              void a.run(async () => {
                await call(
                  "/auth/" + (register ? "register" : "login"),
                  "POST",
                  fields,
                );
                if (register) {
                  setRegister(false);
                  a.notice("Đã tạo tài khoản. Bạn có thể đăng nhập.");
                } else location.assign("/account");
              });
            }}
          >
            {register && (
              <label>
                Họ tên
                <input name="displayName" required maxLength={120} />
              </label>
            )}
            <label>
              Email
              <input name="email" type="email" required autoComplete="email" />
            </label>
            <label>
              Mật khẩu
              <input
                name="password"
                type="password"
                required
                minLength={register ? 8 : 1}
                maxLength={64}
                autoComplete={register ? "new-password" : "current-password"}
              />
            </label>
            <button disabled={a.busy}>
              {register ? "Đăng ký" : "Đăng nhập"}
            </button>
          </form>
          <button onClick={() => setRegister(!register)}>
            {register ? "Đã có tài khoản" : "Tạo tài khoản mới"}
          </button>
        </>
      ) : (
        <p>{a.message ? "" : "Đang kiểm tra phiên…"}</p>
      )}
      <p role="status">{a.message}</p>
    </Screen>
  );
}
