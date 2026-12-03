package vn.edu.dhktpm19att.group10.petfood.tracking;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Aggregate queries for the admin dashboard. Each takes a half-open window [start, end). */
@Repository
class AnalyticsRepository {
    private final JdbcTemplate db;

    AnalyticsRepository(JdbcTemplate db) {
        this.db = db;
    }

    record CtrRow(boolean personalized, long shown, long clicked) {}
    record Viewed(String productId, String name, long views) {}

    /** Sessions that reached product_view, add_to_cart, checkout_start and order_placed, in that time order. */
    List<Long> funnel(OffsetDateTime start, OffsetDateTime end, boolean includeDemo) {
        String events = """
                SELECT anon_token, name, server_received_at AS t FROM behavior_event
                WHERE server_received_at >= ? AND server_received_at < ? AND (? OR NOT is_demo)
                """;
        return db.queryForObject("""
                WITH ev AS (%s),
                s1 AS (SELECT anon_token, min(t) AS t FROM ev WHERE name = 'product_view' GROUP BY anon_token),
                s2 AS (SELECT s.anon_token, min(e.t) AS t FROM s1 s JOIN ev e ON e.anon_token = s.anon_token
                       AND e.name = 'add_to_cart' AND e.t >= s.t GROUP BY s.anon_token),
                s3 AS (SELECT s.anon_token, min(e.t) AS t FROM s2 s JOIN ev e ON e.anon_token = s.anon_token
                       AND e.name = 'checkout_start' AND e.t >= s.t GROUP BY s.anon_token),
                s4 AS (SELECT s.anon_token, min(e.t) AS t FROM s3 s JOIN ev e ON e.anon_token = s.anon_token
                       AND e.name = 'order_placed' AND e.t >= s.t GROUP BY s.anon_token)
                SELECT (SELECT count(*) FROM s1), (SELECT count(*) FROM s2), (SELECT count(*) FROM s3),
                       (SELECT count(*) FROM s4)
                """.formatted(events), (rs, row) -> List.of(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)),
                start, end, includeDemo);
    }

    /** Impressions shown and impressions clicked at least once, split by personalized or popular. */
    List<CtrRow> ctr(OffsetDateTime start, OffsetDateTime end, boolean includeDemo) {
        return db.query("""
                SELECT i.personalized, count(*) AS shown,
                       count(*) FILTER (WHERE EXISTS (SELECT 1 FROM behavior_event e
                           WHERE e.impression_id = i.impression_id AND e.name = 'recommendation_click')) AS clicked
                FROM recommendation_impression i
                WHERE i.created_at >= ? AND i.created_at < ? AND (? OR NOT i.is_demo)
                GROUP BY i.personalized
                """, (rs, row) -> new CtrRow(rs.getBoolean(1), rs.getLong(2), rs.getLong(3)), start, end, includeDemo);
    }

    long visitors(OffsetDateTime start, OffsetDateTime end, boolean includeDemo) {
        return db.queryForObject("""
                SELECT count(DISTINCT subject_key) FROM behavior_event
                WHERE server_received_at >= ? AND server_received_at < ? AND (? OR NOT is_demo)
                """, Long.class, start, end, includeDemo);
    }

    long demoEvents(OffsetDateTime start, OffsetDateTime end) {
        return db.queryForObject("""
                SELECT count(*) FROM behavior_event WHERE server_received_at >= ? AND server_received_at < ? AND is_demo
                """, Long.class, start, end);
    }

    Map<String, Long> consentCounts() {
        return db.queryForObject("""
                SELECT count(*) FILTER (WHERE analytics), count(*) FILTER (WHERE personalization) FROM consent_preference
                """, (rs, row) -> Map.of("analytics", rs.getLong(1), "personalization", rs.getLong(2)));
    }

    /** COMPLETED orders whose COD was collected, by the time it was collected. */
    BigDecimal completedRevenue(OffsetDateTime start, OffsetDateTime end) {
        return db.queryForObject("""
                SELECT coalesce(sum(grand_total), 0) FROM customer_order
                WHERE status = 'COMPLETED' AND payment_status = 'PAID' AND paid_at >= ? AND paid_at < ?
                """, BigDecimal.class, start, end);
    }

    List<Viewed> topViewed(OffsetDateTime start, OffsetDateTime end, boolean includeDemo) {
        return db.query("""
                SELECT p.id, p.name, count(*) AS views FROM behavior_event e JOIN product p ON p.id = e.product_id
                WHERE e.name = 'product_view' AND e.server_received_at >= ? AND e.server_received_at < ?
                  AND (? OR NOT e.is_demo)
                GROUP BY p.id, p.name ORDER BY views DESC, p.id LIMIT 5
                """, (rs, row) -> new Viewed(rs.getString(1), rs.getString(2), rs.getLong(3)), start, end, includeDemo);
    }
}
