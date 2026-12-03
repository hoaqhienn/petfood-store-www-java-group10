package vn.edu.dhktpm19att.group10.petfood.account;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** SQL for {@code user_account}. No business rules here. */
@Repository
class AccountRepository {
    private static final String COLUMNS = "id, email_normalized, display_name, phone, role, status, version, password_hash";
    private static final RowMapper<Account> MAPPER = (rs, row) -> new Account(rs.getLong("id"),
            rs.getString("email_normalized"), rs.getString("display_name"), rs.getString("phone"),
            rs.getString("role"), rs.getString("status"), rs.getLong("version"), rs.getString("password_hash"));
    private static final String ADMIN_FIELDS = """
            u.id, u.email_normalized, u.display_name, u.phone, u.role, u.status, u.created_at, u.version,
            (SELECT count(*) FROM customer_order o WHERE o.customer_id = u.id) AS order_count
            """;
    private static final RowMapper<User> USER = (rs, row) -> new User(rs.getString("id"),
            rs.getString("email_normalized"), rs.getString("display_name"), rs.getString("phone"),
            rs.getString("role"), rs.getString("status"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(), rs.getLong("version"),
            rs.getLong("order_count"));

    private final JdbcTemplate jdbc;

    AccountRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    record Account(long id, String email, String displayName, String phone, String role, String status,
            long version, String passwordHash) {
        Summary summary() { return new Summary(Long.toString(id), email, displayName, phone, role, status, version); }
    }

    record Summary(String id, String email, String displayName, String phone, String role, String status,
            long version) {}

    /** The admin view of an account, with how many orders it has. */
    record User(String id, String email, String displayName, String phone, String role, String status,
            Instant createdAt, long version, long orderCount) {}

    record Locked(String displayName, String phone, String role, String status, long version) {}

    // ---- sign-up and sign-in ----

    /** Inserts a CUSTOMER; empty when the normalized email already exists (also under concurrency). */
    Optional<Account> insertCustomer(String email, String name, String hash) {
        return jdbc.query("""
                INSERT INTO user_account(email_normalized, display_name, password_hash, role, status)
                VALUES (?, ?, ?, 'CUSTOMER', 'ACTIVE')
                ON CONFLICT (email_normalized) DO NOTHING RETURNING
                """ + COLUMNS, MAPPER, email, name, hash).stream().findFirst();
    }

    /** Returns false when an account with this email already exists; it is never changed. */
    boolean insertAdminIfAbsent(String email, String name, String hash) {
        return jdbc.update("""
                INSERT INTO user_account(email_normalized, display_name, password_hash, role, status)
                VALUES (?, ?, ?, 'ADMIN', 'ACTIVE')
                ON CONFLICT (email_normalized) DO NOTHING
                """, email, name, hash) == 1;
    }

    Optional<Account> byEmail(String email) {
        return jdbc.query("SELECT " + COLUMNS + " FROM user_account WHERE email_normalized = ?",
                MAPPER, email).stream().findFirst();
    }

    Optional<Account> byId(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM user_account WHERE id = ?",
                MAPPER, id).stream().findFirst();
    }

    // ---- access checks ----

    boolean isActiveAdmin(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM user_account WHERE id = ? AND status = 'ACTIVE' AND role = 'ADMIN')
                """, Boolean.class, id));
    }

    boolean isActiveBuyer(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM user_account WHERE id = ?
                    AND status = 'ACTIVE' AND role IN ('CUSTOMER', 'ADMIN'))
                """, Boolean.class, id));
    }

    /** Locks the account row so orders of one customer are serialized; false when locked or not a buyer. */
    boolean lockActiveBuyer(long id) {
        return !jdbc.queryForList("""
                SELECT id FROM user_account WHERE id = ? AND status = 'ACTIVE' AND role IN ('CUSTOMER', 'ADMIN')
                FOR UPDATE
                """, Long.class, id).isEmpty();
    }

    // ---- admin user management ----

    long count(String q, String status, String role) {
        var args = new ArrayList<Object>();
        return jdbc.queryForObject("SELECT count(*)" + where(q, status, role, args), Long.class, args.toArray());
    }

    List<User> search(String q, String status, String role, int size, long offset) {
        var args = new ArrayList<Object>();
        String where = where(q, status, role, args);
        args.add(size);
        args.add(offset);
        return jdbc.query("SELECT " + ADMIN_FIELDS + where + " ORDER BY u.created_at DESC, u.id DESC LIMIT ? OFFSET ?",
                USER, args.toArray());
    }

    private static String where(String q, String status, String role, List<Object> args) {
        var where = new StringBuilder(" FROM user_account u WHERE TRUE");
        if (!q.isBlank()) {
            where.append(" AND (strpos(u.email_normalized, lower(?)) > 0 OR strpos(lower(u.display_name), lower(?)) > 0)");
            args.add(q.strip());
            args.add(q.strip());
        }
        if (status != null) {
            where.append(" AND u.status = ?");
            args.add(status);
        }
        if (role != null) {
            where.append(" AND u.role = ?");
            args.add(role);
        }
        return where.toString();
    }

    Optional<User> findUser(long id) {
        return jdbc.query("SELECT " + ADMIN_FIELDS + " FROM user_account u WHERE u.id = ?", USER, id)
                .stream().findFirst();
    }

    Optional<Locked> lock(long id) {
        return jdbc.query("SELECT display_name, phone, role, status, version FROM user_account WHERE id = ? FOR UPDATE",
                (rs, row) -> new Locked(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getLong(5)), id).stream().findFirst();
    }

    /** Locks every ACTIVE admin, so two admins cannot lock each other out at the same time. */
    List<Long> lockActiveAdmins() {
        return jdbc.queryForList("""
                SELECT id FROM user_account WHERE role = 'ADMIN' AND status = 'ACTIVE' ORDER BY id FOR UPDATE
                """, Long.class);
    }

    long countOrders(long id) {
        return jdbc.queryForObject("SELECT count(*) FROM customer_order WHERE customer_id = ?", Long.class, id);
    }

    void update(long id, String displayName, String phone, String status) {
        jdbc.update("""
                UPDATE user_account SET display_name = ?, phone = ?, status = ?, version = version + 1 WHERE id = ?
                """, displayName, phone, status, id);
    }

    void delete(long id) {
        jdbc.update("DELETE FROM user_account WHERE id = ?", id);
    }
}
