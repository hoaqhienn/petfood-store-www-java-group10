package vn.edu.dhktpm19att.group10.petfood.pet;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** SQL for {@code pet_profile}. Every query is scoped by owner, so another owner's pet is never found. */
@Repository
class PetRepository {
    private static final String SELECT = """
            SELECT id, name, species, birth_date, estimated_age_months, weight_grams, preferences, created_at, version
            FROM pet_profile
            """;
    private static final RowMapper<Pet> PET = (rs, row) -> new Pet(rs.getString("id"), rs.getString("name"),
            rs.getString("species"), rs.getObject("birth_date", LocalDate.class),
            (Integer) rs.getObject("estimated_age_months"), (Integer) rs.getObject("weight_grams"),
            rs.getString("preferences"), rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getLong("version"));

    private final JdbcTemplate db;

    PetRepository(JdbcTemplate db) {
        this.db = db;
    }

    record Pet(String id, String name, String species, LocalDate birthDate, Integer estimatedAgeMonths,
            Integer weightGrams, String preferences, Instant createdAt, long version) {}

    List<Pet> findByOwner(long owner) {
        return db.query(SELECT + " WHERE owner_id = ? ORDER BY id", PET, owner);
    }

    Optional<Pet> find(long owner, long id) {
        return db.query(SELECT + " WHERE id = ? AND owner_id = ?", PET, id, owner).stream().findFirst();
    }

    Optional<Pet> lock(long owner, long id) {
        return db.query(SELECT + " WHERE id = ? AND owner_id = ? FOR UPDATE", PET, id, owner).stream().findFirst();
    }

    long countByOwner(long owner) {
        return db.queryForObject("SELECT count(*) FROM pet_profile WHERE owner_id = ?", Long.class, owner);
    }

    long insert(long owner, Pet v) {
        return db.queryForObject("""
                INSERT INTO pet_profile (owner_id, name, species, birth_date, estimated_age_months, weight_grams,
                                         preferences)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, owner, v.name(), v.species(), v.birthDate(), v.estimatedAgeMonths(),
                v.weightGrams(), v.preferences());
    }

    void update(long id, Pet v) {
        db.update("""
                UPDATE pet_profile SET name = ?, species = ?, birth_date = ?, estimated_age_months = ?,
                    weight_grams = ?, preferences = ?, version = version + 1
                WHERE id = ?
                """, v.name(), v.species(), v.birthDate(), v.estimatedAgeMonths(), v.weightGrams(), v.preferences(), id);
    }

    boolean delete(long owner, long id) {
        return db.update("DELETE FROM pet_profile WHERE id = ? AND owner_id = ?", id, owner) > 0;
    }
}
