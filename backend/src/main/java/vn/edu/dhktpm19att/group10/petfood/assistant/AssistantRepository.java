package vn.edu.dhktpm19att.group10.petfood.assistant;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** SQL the assistant needs besides product search: the owner's pet and the product embedding index. */
@Repository
class AssistantRepository {
    private final JdbcTemplate db;

    AssistantRepository(JdbcTemplate db) {
        this.db = db;
    }

    /** Only the fields the model may see: no pet name, owner or contact data. */
    record PetFacts(String species, LocalDate birthDate, Integer estimatedAgeMonths, Integer weightGrams,
            String preferences) {}

    /** The product text to embed, plus the content version it was read at. */
    record DueProduct(long id, long version, String name, String brand, String category, String species,
            String lifeStage, int weightGrams, String description) {}

    /** A pet of this owner, only while the owner is ACTIVE. */
    Optional<PetFacts> findOwnedPet(long petId, long ownerId) {
        return db.query("""
                SELECT p.species, p.birth_date, p.estimated_age_months, p.weight_grams, p.preferences
                FROM pet_profile p JOIN user_account u ON u.id = p.owner_id
                WHERE p.id = ? AND p.owner_id = ? AND u.status = 'ACTIVE'
                """, (rs, row) -> new PetFacts(rs.getString(1), rs.getObject(2, LocalDate.class),
                (Integer) rs.getObject(3), (Integer) rs.getObject(4), rs.getString(5)), petId, ownerId)
                .stream().findFirst();
    }

    /** ACTIVE products with no vector for this model, or a vector of an older content version. */
    List<DueProduct> dueForEmbedding(String model, int batch) {
        return db.query("""
                SELECT p.id, p.content_version, p.name, p.brand, p.species, p.life_stage, p.weight_grams,
                       p.description, c.name AS category
                FROM product p JOIN category c ON c.id = p.category_id
                LEFT JOIN product_embedding e ON e.product_id = p.id AND e.model_id = ?
                WHERE p.status = 'ACTIVE' AND (e.product_id IS NULL OR e.content_version <> p.content_version)
                ORDER BY p.id LIMIT ?
                """, (rs, row) -> new DueProduct(rs.getLong("id"), rs.getLong("content_version"), rs.getString("name"),
                rs.getString("brand"), rs.getString("category"), rs.getString("species"), rs.getString("life_stage"),
                rs.getInt("weight_grams"), rs.getString("description")), model, batch);
    }

    /** The version check stops an older read from overwriting a vector of a newer edit. Returns rows stored. */
    int saveEmbedding(long productId, String model, long version, float[] vector) {
        return db.update("""
                INSERT INTO product_embedding (product_id, model_id, content_version, embedding)
                SELECT ?, ?, ?, CAST(? AS vector) WHERE EXISTS (
                    SELECT 1 FROM product WHERE id = ? AND content_version = ?)
                ON CONFLICT (product_id, model_id) DO UPDATE
                SET content_version = EXCLUDED.content_version, embedding = EXCLUDED.embedding, updated_at = now()
                WHERE product_embedding.content_version <= EXCLUDED.content_version
                """, productId, model, version, ProductRetrieval.vector(vector), productId, version);
    }
}
