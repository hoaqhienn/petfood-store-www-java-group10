package vn.edu.dhktpm19att.group10.petfood.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A product category. {@link Product} points here with {@code @ManyToOne}; there is no products collection,
 * since a category is its own aggregate and may hold many products (counts are queried instead).
 */
@Entity
@Table(name = "category")
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(nullable = false)
    private String status;

    @Version
    private long version;

    protected Category() {}

    Category(String name, String slug, String status) {
        this.name = name;
        this.slug = slug;
        this.status = status;
    }

    void update(String name, String slug, String status) {
        this.name = name;
        this.slug = slug;
        this.status = status;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getSlug() { return slug; }
    public String getStatus() { return status; }
    public long getVersion() { return version; }
}
