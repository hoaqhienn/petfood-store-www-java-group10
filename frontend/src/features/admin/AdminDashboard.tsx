import { useEffect, useState } from "react";
import { api, errorMessage } from "../../shared/http";
import { formatPrice } from "../../shared/types";
import { Alert, Loading, PageHead } from "../../shared/ui";

interface Report {
  window: { dateFrom: string; dateTo: string; timezone: string };
  demoIncluded: boolean;
  demoEventsInWindow: number;
  consentingVisitors: number;
  consentCounts: { analytics: number; personalization: number };
  funnel: Record<string, number>;
  ctr: {
    impressions: number;
    clicked: number;
    ctr: string | null;
    byGroup: { group: string; impressions: number; clicked: number; ctr: string | null }[];
  };
  completedRevenue: string;
  topViewedProducts: { productId: string; name: string; views: number }[];
  definitions: Record<string, string>;
}

const FUNNEL_LABELS: Record<string, string> = {
  product_view: "Xem sản phẩm",
  add_to_cart: "Thêm vào giỏ",
  checkout_start: "Bắt đầu đặt hàng",
  order_placed: "Đặt hàng thành công",
};

const percent = (value: string | null) => (value === null ? "—" : (Number(value) * 100).toFixed(1) + "%");

export function AdminDashboard() {
  const [dateFrom, setDateFrom] = useState("");
  const [dateTo, setDateTo] = useState("");
  const [includeDemo, setIncludeDemo] = useState(true);
  const [report, setReport] = useState<Report | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    setError("");
    api
      .get<Report>("/admin/analytics", { dateFrom, dateTo, includeDemo })
      .then(setReport)
      .catch((e) => setError(errorMessage(e)));
  }, [dateFrom, dateTo, includeDemo]);

  const first = report ? Math.max(1, report.funnel.product_view || 0) : 1;
  return (
    <section>
      <PageHead eyebrow="QUẢN TRỊ" title="Tổng quan cửa hàng" />
      <div className="filters">
        <label className="field">
          <span>Từ ngày</span>
          <input type="date" value={dateFrom} onChange={(e) => setDateFrom(e.target.value)} />
        </label>
        <label className="field">
          <span>Đến ngày</span>
          <input type="date" value={dateTo} onChange={(e) => setDateTo(e.target.value)} />
        </label>
        <label className="checkbox">
          <input type="checkbox" checked={includeDemo} onChange={(e) => setIncludeDemo(e.target.checked)} /> Gồm dữ liệu demo
        </label>
      </div>
      <Alert>{error}</Alert>
      {!report ? (
        !error && <Loading />
      ) : (
        <>
          <p className="small muted">
            Khoảng {report.window.dateFrom} → {report.window.dateTo} ({report.window.timezone})
            {report.demoIncluded ? ` · gồm ${report.demoEventsInWindow} sự kiện demo` : " · không gồm dữ liệu demo"}
          </p>
          <div className="kpi-grid">
            <div className="kpi">
              <span>Doanh thu đã thu (COD)</span>
              <strong>{formatPrice(report.completedRevenue)}</strong>
            </div>
            <div className="kpi">
              <span>Khách đồng ý thống kê có hoạt động</span>
              <strong>{report.consentingVisitors}</strong>
            </div>
            <div className="kpi">
              <span>Tỉ lệ click gợi ý (CTR)</span>
              <strong>{percent(report.ctr.ctr)}</strong>
              <small>
                {report.ctr.clicked}/{report.ctr.impressions} lượt hiển thị
              </small>
            </div>
            <div className="kpi">
              <span>Đồng ý thống kê / cá nhân hóa</span>
              <strong>
                {report.consentCounts.analytics} / {report.consentCounts.personalization}
              </strong>
            </div>
          </div>
          <div className="admin-columns">
            <div className="panel">
              <h2>Phễu mua hàng (số phiên)</h2>
              <div className="funnel">
                {Object.entries(report.funnel).map(([step, count]) => (
                  <div className="funnel-row" key={step}>
                    <span>{FUNNEL_LABELS[step] || step}</span>
                    <div className="funnel-bar">
                      <i style={{ width: `${(count / first) * 100}%` }} />
                    </div>
                    <strong>{count}</strong>
                  </div>
                ))}
              </div>
              <p className="small muted">{report.definitions.funnel}</p>
            </div>
            <div className="panel">
              <h2>Gợi ý theo nhóm</h2>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Nhóm</th>
                    <th className="num">Hiển thị</th>
                    <th className="num">Click</th>
                    <th className="num">CTR</th>
                  </tr>
                </thead>
                <tbody>
                  {report.ctr.byGroup.length === 0 && (
                    <tr>
                      <td colSpan={4} className="muted">
                        Chưa có lượt hiển thị gợi ý.
                      </td>
                    </tr>
                  )}
                  {report.ctr.byGroup.map((group) => (
                    <tr key={group.group}>
                      <td>{group.group === "personalized" ? "Cá nhân hóa" : "Bán chạy"}</td>
                      <td className="num">{group.impressions}</td>
                      <td className="num">{group.clicked}</td>
                      <td className="num">{percent(group.ctr)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <h2 className="spaced">Sản phẩm được xem nhiều</h2>
              <ol className="top-list">
                {report.topViewedProducts.length === 0 && <li className="muted">Chưa có dữ liệu.</li>}
                {report.topViewedProducts.map((product) => (
                  <li key={product.productId}>
                    <a className="link" href={"/products/" + product.productId + "?source=api"}>
                      {product.name}
                    </a>
                    <span>{product.views} lượt</span>
                  </li>
                ))}
              </ol>
            </div>
          </div>
          <details className="panel definitions">
            <summary>Cách tính các chỉ số</summary>
            <dl>
              {Object.entries(report.definitions).map(([key, text]) => (
                <div key={key}>
                  <dt>{key}</dt>
                  <dd>{text}</dd>
                </div>
              ))}
            </dl>
          </details>
        </>
      )}
    </section>
  );
}
