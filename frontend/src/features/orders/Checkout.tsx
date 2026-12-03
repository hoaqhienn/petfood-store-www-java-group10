import { useState } from "react";
import { call, ServiceError } from "../../shared/service";
import { useAction } from "../../shared/Screen";
import { formatPrice } from "../../shared/types";
type Quote = {
  cartToken: string;
  cartRevision: number;
  quoteToken: string;
  grandTotal: string;
  shippingFee: string;
  items: {
    productId: string;
    name: string;
    quantity: number;
    lineTotal: string;
  }[];
};
export function Checkout({ revision }: { revision: number }) {
  const [quote, setQuote] = useState<Quote>(),
    [intent, setIntent] = useState<{ key: string; body: object }>();
  const a = useAction();
  return (
    <section className="service-screen">
      <h2>Đặt hàng COD</h2>
      {!quote ? (
        <button
          disabled={a.busy}
          onClick={() =>
            a.run(async () =>
              setQuote(
                await call<Quote>("/checkout/preview", "POST", {
                  cartRevision: revision,
                }),
              ),
            )
          }
        >
          Xem lại đơn hàng
        </button>
      ) : (
        <>
          <ul>
            {quote.items.map((i) => (
              <li key={i.productId}>
                {i.name} × {i.quantity} · {formatPrice(i.lineTotal)}
              </li>
            ))}
          </ul>
          <p>
            Phí giao {formatPrice(quote.shippingFee)} · Tổng{" "}
            {formatPrice(quote.grandTotal)}
          </p>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const recipient = Object.fromEntries(
                new FormData(e.currentTarget),
              );
              void a.run(async () => {
                const request = intent ?? {
                  key: crypto.randomUUID(),
                  body: {
                    recipient,
                    cartToken: quote.cartToken,
                    cartRevision: quote.cartRevision,
                    quoteToken: quote.quoteToken,
                    paymentMethod: "COD",
                  },
                };
                setIntent(request);
                try {
                  const order = await call<{ id: string }>(
                    "/orders",
                    "POST",
                    request.body,
                    { "Idempotency-Key": request.key },
                  );
                  location.assign("/orders/" + order.id);
                } catch (err) {
                  if (err instanceof ServiceError && err.status < 500) {
                    setIntent(undefined);
                    setQuote(undefined);
                  }
                  throw err;
                }
              });
            }}
          >
            {[
              ["name", "Tên người nhận"],
              ["phone", "Điện thoại"],
              ["address", "Địa chỉ"],
            ].map(([key, label]) => (
              <label key={key}>
                {label}
                <input
                  name={key}
                  required
                  readOnly={!!intent}
                  maxLength={
                    key === "address" ? 500 : key === "name" ? 120 : 20
                  }
                />
              </label>
            ))}
            <button disabled={a.busy}>
              {intent
                ? "Kiểm tra lại yêu cầu đặt hàng"
                : "Xác nhận đặt hàng COD"}
            </button>
          </form>
        </>
      )}
      <p role="status">
        {a.message} {a.message && <a href="/account">Tài khoản</a>}
      </p>
    </section>
  );
}
