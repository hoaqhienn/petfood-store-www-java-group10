package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.math.BigDecimal;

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

/**
 * A product, many-to-one with its {@link Category} (loaded lazily). Stock changes only through
 * {@link #adjustStock}; checkout changes it with row-locked SQL and also bumps {@code version}, so a stale admin
 * form is rejected.
 */
@Entity
@Table(name = "product")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, unique = true)
    private String sku;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false)
    private String species;

    @Column(name = "life_stage", nullable = false)
    private String lifeStage;

    @Column(nullable = false)
    private String brand;

    @Column(name = "weight_grams", nullable = false)
    private int weightGrams;

    @Column(nullable = false, precision = 18, scale = 0)
    private BigDecimal price;

    @Column(name = "available_stock", nullable = false)
    private int availableStock;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(nullable = false)
    private String status;

    /** Bumped when text the AI index uses changes, so the product is embedded again. */
    @Column(name = "content_version", nullable = false)
    private long contentVersion;

    @Version
    private long version;

    protected Product() {}

    Product(Category category, Values values, int initialStock) {
        this.category = category;
        this.availableStock = initialStock;
        apply(values);
    }

    /** The writable fields of a product, already validated by the service. */
    record Values(String sku, String name, String description, String species, String lifeStage, String brand,
            int weightGrams, BigDecimal price, String imageUrl, String status) {}

    void update(Category category, Values values, boolean contentChanged) {
        this.category = category;
        apply(values);
        if (contentChanged) contentVersion++;
    }

    void adjustStock(int delta) {
        availableStock += delta;
    }

    Values values() {
        return new Values(sku, name, description, species, lifeStage, brand, weightGrams, price, imageUrl, status);
    }

    private void apply(Values v) {
        sku = v.sku();
        name = v.name();
        description = v.description();
        species = v.species();
        lifeStage = v.lifeStage();
        brand = v.brand();
        weightGrams = v.weightGrams();
        price = v.price();
        imageUrl = v.imageUrl();
        status = v.status();
    }

    public Long getId() { return id; }
    public Category getCategory() { return category; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getSpecies() { return species; }
    public String getLifeStage() { return lifeStage; }
    public String getBrand() { return brand; }
    public int getWeightGrams() { return weightGrams; }
    public BigDecimal getPrice() { return price; }
    public int getAvailableStock() { return availableStock; }
    public String getImageUrl() { return imageUrl; }
    public String getStatus() { return status; }
    public long getContentVersion() { return contentVersion; }
    public long getVersion() { return version; }
}
