package vn.edu.dhktpm19att.group10.petfood.account;

import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * SQL for {@code user_account} on the sign-up, sign-in and access-check paths (registration needs
 * {@code ON CONFLICT DO NOTHING}). Admin user management uses {@link UserAccountRepository}. No business rules here.
 */
@Repository
class AccountRepository {
    private static final String COLUMNS = "id, email_normalized, display_name, phone, role, status, version, password_hash";
    private static final RowMapper<Account> MAPPER = (rs, row) -> new Account(rs.getLong("id"),
            rs.getString("email_normalized"), rs.getString("display_name"), rs.getString("phone"),
            rs.getString("role"), rs.getString("status"), rs.getLong("version"), rs.getString("password_hash"));

    private final JdbcTemplate jdbc;

    AccountRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    record Account(long id, String email, String displayName, String phone, String role, String status,
            long version, String passwordHash) {}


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
}
