package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** SQL for admin catalog management: categories, products and stock movements. No business rules here. */
@Repository
class AdminCatalogRepository {
    private static final String CATEGORY_SELECT = """
            SELECT c.id, c.name, c.slug, c.status, c.version,
                   (SELECT count(*) FROM product p WHERE p.category_id = c.id) AS product_count
            FROM category c
            """;
    private static final RowMapper<Category> CATEGORY = (rs, row) -> new Category(rs.getString("id"),
            rs.getString("name"), rs.getString("slug"), rs.getString("status"), rs.getLong("version"),
            rs.getLong("product_count"));
    private static final String PRODUCT_SELECT = """
            SELECT p.id, p.sku, p.name, p.description, p.species, p.life_stage, p.brand, p.weight_grams, p.price,
                   p.available_stock, p.image_url, p.status, p.content_version, p.version,
                   c.id AS category_id, c.name AS category_name, c.status AS category_status
            FROM product p JOIN category c ON c.id = p.category_id
            """;
    private static final RowMapper<Product> PRODUCT = (rs, row) -> new Product(rs.getString("id"),
            rs.getString("sku"), rs.getString("name"), rs.getString("description"), rs.getString("species"),
            rs.getString("life_stage"), rs.getString("brand"), rs.getInt("weight_grams"),
            rs.getBigDecimal("price").toPlainString(), rs.getInt("available_stock"), rs.getString("image_url"),
            rs.getString("status"), rs.getLong("content_version"), rs.getLong("version"),
            rs.getString("category_id"), rs.getString("category_name"), rs.getString("category_status"));

    private final JdbcTemplate db;

    AdminCatalogRepository(JdbcTemplate db) {
        this.db = db;
    }

    record Category(String id, String name, String slug, String status, long version, long productCount) {}
    record Product(String id, String sku, String name, String description, String species, String lifeStage,
            String brand, int weightGrams, String price, int availableStock, String imageUrl, String status,
            long contentVersion, long version, String categoryId, String categoryName, String categoryStatus) {}
    record CategoryRow(String name, String slug, String status, long version) {}
    /** The writable state of a product, read under lock. */
    record ProductRow(long categoryId, String sku, String name, String description, String species,
            String lifeStage, String brand, int weightGrams, BigDecimal price, String imageUrl, String status,
            int stock, long version) {}
    /** Values validated by the service, ready to be written. */
    record ProductValues(String sku, String name, String description, String species, String lifeStage,
            String brand, int weightGrams, BigDecimal price, String imageUrl, String status) {}

    // ---- categories ----

    long countCategories(String q, String status) {
        var args = new ArrayList<Object>();
        return db.queryForObject("SELECT count(*) FROM category c" + categoryWhere(q, status, args), Long.class,
                args.toArray());
    }

    List<Category> searchCategories(String q, String status, int size, long offset) {
        var args = new ArrayList<Object>();
        String where = categoryWhere(q, status, args);
        args.add(size);
        args.add(offset);
        return db.query(CATEGORY_SELECT + where + " ORDER BY c.name, c.id LIMIT ? OFFSET ?", CATEGORY, args.toArray());
    }

    private static String categoryWhere(String q, String status, List<Object> args) {
        var where = new StringBuilder(" WHERE TRUE");
        if (!q.isBlank()) {
            where.append(" AND (strpos(lower(c.name), lower(?)) > 0 OR strpos(c.slug, lower(?)) > 0)");
            args.add(q.strip());
            args.add(q.strip());
        }
        if (status != null) {
            where.append(" AND c.status = ?");
            args.add(status);
        }
        return where.toString();
    }

    Optional<Category> findCategory(long id) {
        return db.query(CATEGORY_SELECT + " WHERE c.id = ?", CATEGORY, id).stream().findFirst();
    }

    boolean slugExists(String slug, Long exceptId) {
        return exceptId == null
                ? Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS (SELECT 1 FROM category WHERE slug = ?)",
                        Boolean.class, slug))
                : Boolean.TRUE.equals(db.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM category WHERE slug = ? AND id <> ?)", Boolean.class, slug, exceptId));
    }

    long insertCategory(String name, String slug, String status) {
        return db.queryForObject("INSERT INTO category (name, slug, status) VALUES (?, ?, ?) RETURNING id",
                Long.class, name, slug, status);
    }

    Optional<CategoryRow> lockCategoryRow(long id) {
        return db.query("SELECT name, slug, status, version FROM category WHERE id = ? FOR UPDATE",
                (rs, row) -> new CategoryRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)), id)
                .stream().findFirst();
    }

    boolean lockCategory(long id) {
        return !db.queryForList("SELECT id FROM category WHERE id = ? FOR UPDATE", Long.class, id).isEmpty();
    }

    boolean categoryExists(long id) {
        return !db.queryForList("SELECT id FROM category WHERE id = ?", Long.class, id).isEmpty();
    }

    void updateCategory(long id, String name, String slug, String status) {
        db.update("UPDATE category SET name = ?, slug = ?, status = ?, version = version + 1 WHERE id = ?",
                name, slug, status, id);
    }

    /** Counts hidden products too. */
    long countProductsIn(long categoryId) {
        return db.queryForObject("SELECT count(*) FROM product WHERE category_id = ?", Long.class, categoryId);
    }

    void deleteCategory(long id) {
        db.update("DELETE FROM category WHERE id = ?", id);
    }

    // ---- products ----

    long countProducts(String q, Long categoryId, String status) {
        var args = new ArrayList<Object>();
        return db.queryForObject("SELECT count(*) FROM product p" + productWhere(q, categoryId, status, args),
                Long.class, args.toArray());
    }

    List<Product> searchProducts(String q, Long categoryId, String status, int size, long offset) {
        var args = new ArrayList<Object>();
        String where = productWhere(q, categoryId, status, args);
        args.add(size);
        args.add(offset);
        return db.query(PRODUCT_SELECT + where + " ORDER BY p.name, p.id LIMIT ? OFFSET ?", PRODUCT, args.toArray());
    }

    private static String productWhere(String q, Long categoryId, String status, List<Object> args) {
        var where = new StringBuilder(" WHERE TRUE");
        if (!q.isBlank()) {
            where.append(" AND (strpos(lower(p.name), lower(?)) > 0 OR strpos(lower(p.sku), lower(?)) > 0)");
            args.add(q.strip());
            args.add(q.strip());
        }
        if (categoryId != null) {
            where.append(" AND p.category_id = ?");
            args.add(categoryId);
        }
        if (status != null) {
            where.append(" AND p.status = ?");
            args.add(status);
        }
        return where.toString();
    }

    Optional<Product> findProduct(long id) {
        return db.query(PRODUCT_SELECT + " WHERE p.id = ?", PRODUCT, id).stream().findFirst();
    }

    boolean skuExists(String sku, Long exceptId) {
        return exceptId == null
                ? Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS (SELECT 1 FROM product WHERE sku = ?)",
                        Boolean.class, sku))
                : Boolean.TRUE.equals(db.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM product WHERE sku = ? AND id <> ?)", Boolean.class, sku, exceptId));
    }

    long insertProduct(long categoryId, ProductValues v, int initialStock) {
        return db.queryForObject("""
                INSERT INTO product (category_id, sku, name, description, species, life_stage, brand, weight_grams,
                                     price, available_stock, image_url, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, categoryId, v.sku(), v.name(), v.description(), v.species(), v.lifeStage(),
                v.brand(), v.weightGrams(), v.price(), initialStock, v.imageUrl(), v.status());
    }

    Optional<Long> categoryOfProduct(long productId) {
        return db.queryForList("SELECT category_id FROM product WHERE id = ?", Long.class, productId)
                .stream().findFirst();
    }

    /** Locks categories in ascending id order, the order checkout uses. */
    void lockCategories(Collection<Long> sortedIds) {
        db.queryForList("SELECT id FROM category WHERE id IN (" + String.join(",", sortedIds.stream().map(x -> "?").toList())
                + ") ORDER BY id FOR UPDATE", Long.class, sortedIds.toArray());
    }

    Optional<ProductRow> lockProductRow(long productId) {
        return db.query("""
                SELECT category_id, sku, name, description, species, life_stage, brand, weight_grams, price,
                       image_url, status, available_stock, version
                FROM product WHERE id = ? FOR UPDATE
                """, (rs, row) -> new ProductRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getString(6), rs.getString(7), rs.getInt(8), rs.getBigDecimal(9),
                rs.getString(10), rs.getString(11), rs.getInt(12), rs.getLong(13)), productId).stream().findFirst();
    }

    /** contentChanged bumps content_version so the AI index re-embeds the product. */
    void updateProduct(long id, long categoryId, ProductValues v, boolean contentChanged) {
        db.update("""
                UPDATE product SET category_id = ?, sku = ?, name = ?, description = ?, species = ?, life_stage = ?,
                    brand = ?, weight_grams = ?, price = ?, image_url = ?, status = ?,
                    content_version = content_version + ?, version = version + 1
                WHERE id = ?
                """, categoryId, v.sku(), v.name(), v.description(), v.species(), v.lifeStage(), v.brand(),
                v.weightGrams(), v.price(), v.imageUrl(), v.status(), contentChanged ? 1 : 0, id);
    }

    void changeStock(long productId, int delta) {
        db.update("UPDATE product SET available_stock = available_stock + ?, version = version + 1 WHERE id = ?",
                delta, productId);
    }

    void insertAdminMovement(long productId, String sku, long admin, int delta, String reason) {
        db.update("""
                INSERT INTO inventory_movement(product_id, sku_snapshot, actor_id, delta, reason)
                VALUES (?, ?, ?, ?, ?)
                """, productId, sku, admin, delta, "ADMIN_ADJUSTMENT: " + reason);
    }

    /** Counts lines in any order, cancelled ones included. */
    long countOrderLines(long productId) {
        return db.queryForObject("SELECT count(*) FROM order_item WHERE product_id = ?", Long.class, productId);
    }

    /** inventory_movement keeps its sku_snapshot; its product_id becomes NULL through the FK. */
    void deleteProduct(long id) {
        db.update("DELETE FROM product WHERE id = ?", id);
    }
}
