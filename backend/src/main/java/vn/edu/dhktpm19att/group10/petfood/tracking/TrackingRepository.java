package vn.edu.dhktpm19att.group10.petfood.tracking;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** SQL for consent, behaviour events, recommendation impressions and the picks shown to a visitor. */
@Repository
class TrackingRepository {
    private final JdbcTemplate db;

    TrackingRepository(JdbcTemplate db) {
        this.db = db;
    }

    record ConsentRow(boolean analytics, boolean personalization, Instant updatedAt) {}
    record Pick(String id, String name, String price, int availableStock) {}
    record ViewedProfile(String species, String lifeStage) {}

    // ---- consent ----

    Optional<ConsentRow> findConsent(String subjectKey) {
        return db.query("""
                SELECT analytics, personalization, updated_at FROM consent_preference WHERE subject_key = ?
                """, (rs, row) -> new ConsentRow(rs.getBoolean(1), rs.getBoolean(2),
                rs.getObject(3, OffsetDateTime.class).toInstant()), subjectKey).stream().findFirst();
    }

    void saveConsent(String subjectKey, Long userId, boolean analytics, boolean personalization, String policy) {
        db.update("""
                INSERT INTO consent_preference (subject_key, user_id, analytics, personalization, policy_version)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (subject_key) DO UPDATE SET analytics = EXCLUDED.analytics,
                    personalization = EXCLUDED.personalization, policy_version = EXCLUDED.policy_version,
                    updated_at = now()
                """, subjectKey, userId, analytics, personalization, policy);
    }

    /** Removes what was collected under a consent that has been withdrawn. Orders are never touched. */
    void deleteBehaviour(String subjectKey) {
        db.update("DELETE FROM behavior_event WHERE subject_key = ?", subjectKey);
        db.update("DELETE FROM recommendation_impression WHERE subject_key = ?", subjectKey);
    }

    // ---- events ----

    /** Returns 1 when stored, 0 when this eventId was already stored. */
    int insertEvent(UUID eventId, String name, String subjectKey, String anonToken, Long userId, Long productId,
            UUID impressionId, String metadataJson, Instant clientTime) {
        return db.update("""
                INSERT INTO behavior_event (event_id, name, subject_key, anon_token, user_id, product_id,
                                            impression_id, metadata, client_time)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?)
                ON CONFLICT (event_id) DO NOTHING
                """, eventId, name, subjectKey, anonToken, userId, productId, impressionId, metadataJson,
                clientTime == null ? null : java.sql.Timestamp.from(clientTime));
    }

    boolean productExists(long productId) {
        return db.queryForObject("SELECT count(*) FROM product WHERE id = ?", Integer.class, productId) > 0;
    }

    /** The product of an impression issued to this same visitor, if any. */
    Optional<Long> impressionProduct(UUID impressionId, String subjectKey) {
        return db.query("""
                SELECT product_id FROM recommendation_impression WHERE impression_id = ? AND subject_key = ?
                """, (rs, row) -> (Long) rs.getObject(1), impressionId, subjectKey).stream().findFirst();
    }

    // ---- recommendations ----

    /** The species and life stage this visitor viewed most in the last 90 days. */
    Optional<ViewedProfile> mostViewed(String subjectKey) {
        return db.query("""
                SELECT p.species, p.life_stage, count(*) AS views
                FROM behavior_event e JOIN product p ON p.id = e.product_id
                WHERE e.subject_key = ? AND e.name IN ('product_view', 'add_to_cart')
                  AND e.server_received_at > now() - interval '90 days' AND p.species IN ('DOG', 'CAT')
                GROUP BY p.species, p.life_stage ORDER BY views DESC, p.species LIMIT 1
                """, (rs, row) -> new ViewedProfile(rs.getString(1), rs.getString(2)), subjectKey).stream().findFirst();
    }

    Optional<String> mostCommonPetSpecies(long userId) {
        return db.queryForList("""
                SELECT species FROM pet_profile WHERE owner_id = ? GROUP BY species ORDER BY count(*) DESC, species LIMIT 1
                """, String.class, userId).stream().findFirst();
    }

    /** Products in stock for a species (and life stage when known), best sellers first. */
    List<Pick> picksFor(String species, String lifeStage, int limit) {
        return db.query("""
                SELECT p.id, p.name, p.price, p.available_stock FROM product p JOIN category c ON c.id = p.category_id
                WHERE p.status = 'ACTIVE' AND c.status = 'ACTIVE' AND p.available_stock > 0
                  AND p.species IN (?, 'BOTH') AND (CAST(? AS text) IS NULL OR p.life_stage IN (?, 'ALL'))
                ORDER BY (SELECT count(*) FROM order_item i WHERE i.product_id = p.id) DESC, p.name, p.id
                LIMIT ?
                """, (rs, row) -> new Pick(rs.getString(1), rs.getString(2), rs.getBigDecimal(3).toPlainString(),
                rs.getInt(4)), species, lifeStage, lifeStage, limit);
    }

    /** Products in stock, most sold in non-cancelled orders of the last 30 days first. */
    List<Pick> popular(int limit) {
        return db.query("""
                SELECT p.id, p.name, p.price, p.available_stock FROM product p JOIN category c ON c.id = p.category_id
                WHERE p.status = 'ACTIVE' AND c.status = 'ACTIVE' AND p.available_stock > 0
                ORDER BY (SELECT coalesce(sum(i.quantity), 0) FROM order_item i JOIN customer_order o ON o.id = i.order_id
                          WHERE i.product_id = p.id AND o.status <> 'CANCELLED'
                            AND o.created_at > now() - interval '30 days') DESC, p.name, p.id
                LIMIT ?
                """, (rs, row) -> new Pick(rs.getString(1), rs.getString(2), rs.getBigDecimal(3).toPlainString(),
                rs.getInt(4)), limit);
    }

    void insertImpression(UUID impressionId, UUID recommendationId, String subjectKey, String anonToken, Long userId,
            long productId, int position, boolean personalized) {
        db.update("""
                INSERT INTO recommendation_impression (impression_id, recommendation_id, subject_key,
                    anon_token, user_id, product_id, position, personalized)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, impressionId, recommendationId, subjectKey, anonToken, userId, productId, position, personalized);
    }

    // ---- retention ----

    int purgeOlderThan90Days() {
        return db.update("DELETE FROM behavior_event WHERE server_received_at < now() - interval '90 days'")
                + db.update("DELETE FROM recommendation_impression WHERE created_at < now() - interval '90 days'");
    }
}
