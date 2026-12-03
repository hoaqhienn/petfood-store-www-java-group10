package vn.edu.dhktpm19att.group10.petfood.pet;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccount;

/**
 * A pet of one customer: many-to-one with its owner, deleted together with the account by the database
 * ({@code ON DELETE CASCADE}). Orders never reference pets.
 */
@Entity
@Table(name = "pet_profile")
public class PetProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private UserAccount owner;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String species;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(name = "estimated_age_months")
    private Integer estimatedAgeMonths;

    @Column(name = "weight_grams")
    private Integer weightGrams;

    private String preferences;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Version
    private long version;

    protected PetProfile() {}

    PetProfile(UserAccount owner, Values values) {
        this.owner = owner;
        apply(values);
    }

    /** The writable fields, already validated by the service. */
    record Values(String name, String species, LocalDate birthDate, Integer estimatedAgeMonths, Integer weightGrams,
            String preferences) {}

    void apply(Values v) {
        name = v.name();
        species = v.species();
        birthDate = v.birthDate();
        estimatedAgeMonths = v.estimatedAgeMonths();
        weightGrams = v.weightGrams();
        preferences = v.preferences();
    }

    Values values() {
        return new Values(name, species, birthDate, estimatedAgeMonths, weightGrams, preferences);
    }

    public Long getId() { return id; }
    public UserAccount getOwner() { return owner; }
    public String getName() { return name; }
    public String getSpecies() { return species; }
    public LocalDate getBirthDate() { return birthDate; }
    public Integer getEstimatedAgeMonths() { return estimatedAgeMonths; }
    public Integer getWeightGrams() { return weightGrams; }
    public String getPreferences() { return preferences; }
    public Instant getCreatedAt() { return createdAt; }
    public long getVersion() { return version; }
}
