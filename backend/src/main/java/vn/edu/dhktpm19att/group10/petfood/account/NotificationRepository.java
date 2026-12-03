package vn.edu.dhktpm19att.group10.petfood.account;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** SQL for the email outbox ({@code notification_outbox}). */
@Repository
class NotificationRepository {
    private static final String SELECT = """
            SELECT o.id, o.type, o.status, o.attempts, o.next_attempt_at, o.created_at, o.sent_at,
                   o.payload->>'orderCode' AS order_code, a.email_normalized
            FROM notification_outbox o LEFT JOIN user_account a ON a.id = o.aggregate_id
            """;
    private static final RowMapper<Notification> NOTIFICATION = (rs, row) -> new Notification(
            rs.getString("id"), rs.getString("type"), rs.getString("status"), rs.getInt("attempts"),
            instant(rs.getObject("next_attempt_at", OffsetDateTime.class)),
            instant(rs.getObject("created_at", OffsetDateTime.class)),
            instant(rs.getObject("sent_at", OffsetDateTime.class)),
            rs.getString("order_code"), rs.getString("email_normalized"));

    private final JdbcTemplate jdbc;

    NotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** {@code recipient} is the full address here; the service masks it before it leaves the backend. */
    record Notification(String id, String type, String status, int attempts, Instant nextAttemptAt,
            Instant createdAt, Instant sentAt, String orderCode, String recipient) {}

    /** A due email for the worker. A null email means the account was deleted. */
    record Due(UUID id, int attempts, String email, String orderCode) {}

    void enqueueRegistration(long userId) {
        jdbc.update("INSERT INTO notification_outbox(id, type, aggregate_id) VALUES (?, 'REGISTRATION', ?)",
                UUID.randomUUID(), userId);
    }

    /** A deleted account must not receive mail that was still waiting. */
    void cancelPendingFor(long userId) {
        jdbc.update("""
                UPDATE notification_outbox SET status = 'CANCELLED'
                WHERE aggregate_id = ? AND status = 'PENDING' AND type IN ('REGISTRATION', 'ORDER_PLACED')
                """, userId);
    }

    long count(String status, String type) {
        var args = new ArrayList<Object>();
        return jdbc.queryForObject("SELECT count(*) FROM notification_outbox o" + where(status, type, args),
                Long.class, args.toArray());
    }

    List<Notification> search(String status, String type, int size, long offset) {
        var args = new ArrayList<Object>();
        String where = where(status, type, args);
        args.add(size);
        args.add(offset);
        return jdbc.query(SELECT + where + " ORDER BY o.created_at DESC, o.id LIMIT ? OFFSET ?", NOTIFICATION,
                args.toArray());
    }

    private static String where(String status, String type, List<Object> args) {
        var where = new StringBuilder(" WHERE TRUE");
        if (status != null) {
            where.append(" AND o.status = ?");
            args.add(status);
        }
        if (type != null) {
            where.append(" AND o.type = ?");
            args.add(type);
        }
        return where.toString();
    }

    Optional<String> lockStatus(UUID id) {
        return jdbc.queryForList("SELECT status FROM notification_outbox WHERE id = ? FOR UPDATE", String.class, id)
                .stream().findFirst();
    }

    /** The worker picks it up again with a fresh retry budget. */
    void resetForRetry(UUID id) {
        jdbc.update("""
                UPDATE notification_outbox SET status = 'PENDING', attempts = 0, next_attempt_at = now() WHERE id = ?
                """, id);
    }

    Notification find(UUID id) {
        return jdbc.query(SELECT + " WHERE o.id = ?", NOTIFICATION, id).get(0);
    }

    /** Takes one due email and locks it; other workers skip it. */
    Optional<Due> lockNextDue() {
        return jdbc.query("""
                SELECT o.id, o.attempts, a.email_normalized, o.payload->>'orderCode'
                FROM notification_outbox o LEFT JOIN user_account a ON a.id = o.aggregate_id
                WHERE o.type IN ('REGISTRATION', 'ORDER_PLACED')
                    AND o.status = 'PENDING' AND o.next_attempt_at <= now()
                ORDER BY o.next_attempt_at, o.id LIMIT 1 FOR UPDATE OF o SKIP LOCKED
                """, (rs, row) -> new Due(rs.getObject(1, UUID.class), rs.getInt(2), rs.getString(3),
                rs.getString(4))).stream().findFirst();
    }

    void markCancelled(UUID id) {
        jdbc.update("UPDATE notification_outbox SET status = 'CANCELLED' WHERE id = ?", id);
    }

    void markSent(UUID id) {
        jdbc.update("UPDATE notification_outbox SET status = 'SENT', sent_at = now(), attempts = attempts + 1 WHERE id = ?",
                id);
    }

    void markAttemptFailed(UUID id, int attempts, String status, int retryAfterSeconds) {
        jdbc.update("""
                UPDATE notification_outbox SET attempts = ?, status = ?,
                next_attempt_at = now() + (? * interval '1 second') WHERE id = ?
                """, attempts, status, retryAfterSeconds, id);
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}
