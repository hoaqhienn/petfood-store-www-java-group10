package vn.edu.dhktpm19att.group10.petfood.tracking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/**
 * Dashboard numbers with their definitions (BR26). Behaviour figures only cover visitors who consented to
 * analytics; revenue comes from orders and counts COMPLETED, PAID COD orders only (BR18).
 */
@Service
class AnalyticsService {
    private static final ZoneId STORE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<String> FUNNEL = List.of("product_view", "add_to_cart", "checkout_start", "order_placed");
    private static final Map<String, String> DEFINITIONS = Map.of(
            "scope", "Chỉ gồm khách đã đồng ý analytics; khách từ chối không xuất hiện trong số liệu hành vi.",
            "funnel", "Số phiên (token ẩn danh theo Session) đi qua từng bước theo đúng thứ tự thời gian máy chủ"
                    + " nhận; mỗi phiên đếm tối đa một lần mỗi bước.",
            "ctr", "Số impressionId có ít nhất một lượt click chia cho số impressionId đã hiển thị; click lặp không"
                    + " đếm thêm.",
            "revenue", "Tổng grandTotal của đơn COMPLETED đã thu COD (PAID), theo thời điểm thu tiền.",
            "window", "Từ 00:00 ngày bắt đầu đến hết ngày kết thúc theo giờ Việt Nam.");

    private final AccountAccess access;
    private final AnalyticsRepository analytics;

    AnalyticsService(AccountAccess access, AnalyticsRepository analytics) {
        this.access = access;
        this.analytics = analytics;
    }

    record Window(LocalDate dateFrom, LocalDate dateTo, String timezone) {}
    record Ctr(String group, long impressions, long clicked, String ctr) {}
    record CtrSummary(long impressions, long clicked, String ctr, List<Ctr> byGroup) {}
    record Report(Window window, boolean demoIncluded, long demoEventsInWindow, long consentingVisitors,
            Map<String, Long> consentCounts, Map<String, Long> funnel, CtrSummary ctr, String completedRevenue,
            List<TopProduct> topViewedProducts, Map<String, String> definitions) {}
    record TopProduct(String productId, String name, long views) {}

    /** Defaults to the last 30 days; at most 366 days. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Report report(Authentication auth, LocalDate dateFrom, LocalDate dateTo, boolean includeDemo) {
        access.requireActiveAdmin(auth);
        LocalDate to = dateTo == null ? LocalDate.now(STORE_ZONE) : dateTo;
        LocalDate from = dateFrom == null ? to.minusDays(29) : dateFrom;
        if (from.isAfter(to) || from.plusDays(366).isBefore(to)) {
            throw new ApiException(400, "INVALID_QUERY", "Khoảng ngày không hợp lệ (tối đa 366 ngày).");
        }
        OffsetDateTime start = from.atStartOfDay(STORE_ZONE).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(STORE_ZONE).toOffsetDateTime();

        var funnel = analytics.funnel(start, end, includeDemo);
        var steps = new LinkedHashMap<String, Long>();
        for (int i = 0; i < FUNNEL.size(); i++) steps.put(FUNNEL.get(i), funnel.get(i));

        var ctr = analytics.ctr(start, end, includeDemo).stream().map(row -> new Ctr(
                row.personalized() ? "personalized" : "popular", row.shown(), row.clicked(),
                rate(row.clicked(), row.shown()))).toList();
        long shown = ctr.stream().mapToLong(Ctr::impressions).sum();
        long clicked = ctr.stream().mapToLong(Ctr::clicked).sum();

        return new Report(new Window(from, to, STORE_ZONE.getId()), includeDemo, analytics.demoEvents(start, end),
                analytics.visitors(start, end, includeDemo), analytics.consentCounts(), steps,
                new CtrSummary(shown, clicked, rate(clicked, shown), ctr),
                analytics.completedRevenue(start, end).toPlainString(), analytics.topViewed(start, end, includeDemo).stream()
                        .map(v -> new TopProduct(v.productId(), v.name(), v.views())).toList(),
                DEFINITIONS);
    }

    private static String rate(long part, long whole) {
        if (whole == 0) return null;
        return BigDecimal.valueOf(part).divide(BigDecimal.valueOf(whole), 4, RoundingMode.HALF_UP).toPlainString();
    }
}
