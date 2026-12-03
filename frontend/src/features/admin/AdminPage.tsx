import { useState } from "react";
import { call, type Member, type Page } from "../../shared/service";
import { Screen, Resource, useAction } from "../../shared/Screen";
import { AdminForms, type Row } from "./AdminForms";
import { AdminOrder } from "./AdminOrder";
import { formatPrice } from "../../shared/types";
const groups: Record<string, string> = {
  products: "Sản phẩm",
  categories: "Danh mục",
  users: "Người dùng",
  orders: "Đơn hàng",
  notifications: "Thông báo",
  analytics: "Thống kê",
};
export function AdminPage() {
  const [group, setGroup] = useState("products"),
    [page, setPage] = useState(0),
    [q, search] = useState(""),
    [version, refresh] = useState(0),
    [selected, select] = useState("");
  const a = useAction();
  function done() {
    refresh(version + 1);
    select("");
  }
  return (
    <Screen title="Quản trị cửa hàng">
      <Resource<Member> path="/me">
        {(me) =>
          me.role !== "ADMIN" ? (
            <p>Tài khoản này chưa có quyền quản trị.</p>
          ) : (
            <>
              <nav>
                {Object.entries(groups).map(([id, label]) => (
                  <button
                    key={id}
                    aria-pressed={group === id}
                    onClick={() => {
                      setGroup(id);
                      setPage(0);
                      select("");
                      search("");
                    }}
                  >
                    {label}
                  </button>
                ))}
              </nav>
              <h2>{groups[group]}</h2>
              {group === "analytics" ? (
                <Resource<{
                  completedRevenue: string;
                  consentingVisitors: number;
                  topViewedProducts: {
                    productId: string;
                    name: string;
                    views: number;
                  }[];
                }> path="/admin/analytics">
                  {(r) => (
                    <>
                      <p>
                        Doanh thu hoàn tất {formatPrice(r.completedRevenue)} ·
                        Khách đồng ý thống kê {r.consentingVisitors}
                      </p>
                      {r.topViewedProducts.map((p) => (
                        <p key={p.productId}>
                          {p.name} · {p.views} lượt xem
                        </p>
                      ))}
                    </>
                  )}
                </Resource>
              ) : (
                <>
                  {["products", "categories", "users"].includes(group) && (
                    <form
                      key={group}
                      onSubmit={(e) => {
                        e.preventDefault();
                        search(String(new FormData(e.currentTarget).get("q")));
                        setPage(0);
                      }}
                    >
                      <label>
                        Tìm kiếm
                        <input name="q" />
                      </label>
                      <button>Tìm</button>
                    </form>
                  )}
                  {["products", "categories"].includes(group) && (
                    <details key={group + version}>
                      <summary>Thêm mới</summary>
                      <AdminForms group={group} done={done} />
                    </details>
                  )}
                  <Resource<Page<Row>>
                    key={group + version}
                    path={
                      "/admin/" +
                      group +
                      "?page=" +
                      page +
                      "&q=" +
                      encodeURIComponent(q)
                    }
                  >
                    {(r) => (
                      <>
                        {r.items.length === 0 && <p>Chưa có dữ liệu.</p>}
                        {r.items.map((entry) => {
                          const row = (entry.order || entry) as Row;
                          const id = String(row.id);
                          return (
                            <article key={id}>
                              <button
                                onClick={() =>
                                  select(selected === id ? "" : id)
                                }
                              >
                                {String(
                                  row.name ||
                                    row.displayName ||
                                    row.orderCode ||
                                    row.type ||
                                    id,
                                )}
                              </button>{" "}
                              · {String(row.status || "")}
                              {selected === id &&
                                (group === "orders" ? (
                                  <AdminOrder id={id} done={done} />
                                ) : group === "notifications" ? (
                                  <>
                                    <p>Số lần gửi {String(row.attempts)}</p>
                                    {row.status === "FAILED" && (
                                      <button
                                        disabled={a.busy}
                                        onClick={() =>
                                          a.run(async () => {
                                            await call(
                                              "/admin/notifications/" +
                                                id +
                                                "/retry",
                                              "POST",
                                            );
                                            done();
                                          })
                                        }
                                      >
                                        Gửi lại
                                      </button>
                                    )}
                                  </>
                                ) : (
                                  <Resource<Row>
                                    path={"/admin/" + group + "/" + id}
                                  >
                                    {(detail) => (
                                      <>
                                        <p>
                                          {String(
                                            detail.email ||
                                              detail.categoryName ||
                                              detail.slug ||
                                              "",
                                          )}
                                        </p>
                                        <AdminForms
                                          group={group}
                                          row={detail}
                                          done={done}
                                        />
                                        <button
                                          disabled={a.busy}
                                          onClick={() => {
                                            if (confirm("Xóa mục này?"))
                                              void a.run(async () => {
                                                await call(
                                                  "/admin/" + group + "/" + id,
                                                  "DELETE",
                                                );
                                                done();
                                              });
                                          }}
                                        >
                                          Xóa
                                        </button>
                                      </>
                                    )}
                                  </Resource>
                                ))}
                            </article>
                          );
                        })}
                        <button
                          disabled={!page}
                          onClick={() => setPage(page - 1)}
                        >
                          Trước
                        </button>
                        <button
                          disabled={page + 1 >= r.totalPages}
                          onClick={() => setPage(page + 1)}
                        >
                          Sau
                        </button>
                      </>
                    )}
                  </Resource>
                </>
              )}
            </>
          )
        }
      </Resource>
      <p role="status">{a.message}</p>
    </Screen>
  );
}
