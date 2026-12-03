package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.*;

/** SQL for orders, order lines, their history and the stock they reserve. No business rules here. */
@Repository
class OrderRepository {
    private static final ZoneId STORE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String FIELDS = """
            id, order_code, status, payment_method, payment_status,
            subtotal, shipping_fee, grand_total, created_at, paid_at, version
            """;

    private final JdbcTemplate db;
    private final NamedParameterJdbcTemplate named;

    OrderRepository(JdbcTemplate db, NamedParameterJdbcTemplate named) {
        this.db = db;
        this.named = named;
    }

    record OrderState(String status, long version) {}
    record StockLine(long productId, String sku, int quantity) {}
    record OrderedItem(String sku, BigDecimal unitPrice, int quantity) {}
    record SellableStock(long categoryId, BigDecimal price, int quantity) {}
    record Replay(PlacedOrder order, String fingerprint) {}

    // ---- placing an order ----

    Optional<Replay> findReplay(long actor, String key) {
        return named.query("""
                SELECT o.id, o.order_code, o.status, o.payment_status, o.grand_total, r.fingerprint
                FROM checkout_request r JOIN customer_order o ON o.id = r.order_id
                WHERE r.customer_id = :actor AND r.idempotency_key = :key
                """, Map.of("actor", actor, "key", key), (rs, row) -> new Replay(
                new PlacedOrder(rs.getString("id"), rs.getString("order_code"), rs.getString("status"),
                        "COD", rs.getString("payment_status"), rs.getBigDecimal("grand_total").toPlainString()),
                rs.getString("fingerprint"))).stream().findFirst();
    }

    List<Long> categoryIdsOf(List<Long> productIds) {
        return named.queryForList("SELECT DISTINCT category_id FROM product WHERE id IN (:ids)",
                Map.of("ids", productIds), Long.class);
    }

    /** Locks categories before products, in id order, the same order every writer uses. */
    void lockCategoriesThenProducts(List<Long> categoryIds, List<Long> productIds) {
        named.queryForList("SELECT id FROM category WHERE id IN (:ids) ORDER BY id FOR UPDATE",
                Map.of("ids", categoryIds), Long.class);
        named.queryForList("SELECT id FROM product WHERE id IN (:ids) ORDER BY id FOR UPDATE",
                Map.of("ids", productIds), Long.class);
    }

    Optional<SellableStock> sellableStock(long productId) {
        return named.query("""
                SELECT p.category_id, p.price, p.available_stock
                FROM product p JOIN category c ON c.id = p.category_id
                WHERE p.id = :id AND p.status = 'ACTIVE' AND c.status = 'ACTIVE'
                """, Map.of("id", productId), (rs, row) -> new SellableStock(rs.getLong("category_id"),
                rs.getBigDecimal("price"), rs.getInt("available_stock"))).stream().findFirst();
    }

    void insertOrder(UUID id, String code, long actor, Recipient recipient, Quote quote) {
        named.update("""
                INSERT INTO customer_order(id, order_code, customer_id, recipient_name, phone, address_text,
                    subtotal, shipping_fee, grand_total)
                VALUES (:id, :code, :actor, :name, :phone, :address, :subtotal, :shipping, :total)
                """, Map.of("id", id, "code", code, "actor", actor, "name", recipient.name().strip(),
                "phone", recipient.phone(), "address", recipient.address().strip(),
                "subtotal", new BigDecimal(quote.subtotal()), "shipping", new BigDecimal(quote.shippingFee()),
                "total", new BigDecimal(quote.grandTotal())));
    }

    void insertCheckoutRequest(long actor, String key, String fingerprint, OrderRequest body, UUID orderId) {
        named.update("""
                INSERT INTO checkout_request(customer_id, idempotency_key, fingerprint, cart_token, cart_revision, order_id)
                VALUES (:actor, :key, :fingerprint, :token, :revision, :id)
                """, Map.of("actor", actor, "key", key, "fingerprint", fingerprint, "token", body.cartToken(),
                "revision", body.cartRevision(), "id", orderId));
    }

    void insertItem(UUID orderId, QuoteLine line) {
        named.update("""
                INSERT INTO order_item(order_id, product_id, sku_snapshot, name_snapshot, unit_price, quantity, line_total)
                VALUES (:order, :product, :sku, :name, :price, :quantity, :total)
                """, Map.of("order", orderId, "product", Long.valueOf(line.productId()), "sku", line.sku(),
                "name", line.name(), "price", new BigDecimal(line.unitPrice()), "quantity", line.quantity(),
                "total", new BigDecimal(line.lineTotal())));
    }

    void insertPlacedHistoryAndNotification(UUID orderId, long actor, String code) {
        named.update("""
                INSERT INTO order_history(order_id, actor_id, action, to_status)
                VALUES (:id, :actor, 'ORDER_PLACED', 'PENDING')
                """, Map.of("id", orderId, "actor", actor));
        named.update("""
                INSERT INTO notification_outbox(id, type, aggregate_id, payload)
                VALUES (:id, 'ORDER_PLACED', :actor, jsonb_build_object('orderCode', CAST(:code AS text)))
                """, Map.of("id", UUID.randomUUID(), "actor", actor, "code", code));
    }

    // ---- stock ----

    /** Positive delta puts units back on sale, negative takes them. */
    void changeStock(long productId, int delta) {
        db.update("UPDATE product SET available_stock = available_stock + ?, version = version + 1 WHERE id = ?",
                delta, productId);
    }

    void insertMovement(long productId, String sku, UUID orderId, long actor, int delta, String reason) {
        db.update("""
                INSERT INTO inventory_movement(product_id, sku_snapshot, order_id, actor_id, delta, reason)
                VALUES (?, ?, ?, ?, ?, ?)
                """, productId, sku, orderId, actor, delta, reason);
    }

    Optional<Long> categoryOf(long productId) {
        return db.queryForList("SELECT category_id FROM product WHERE id = ?", Long.class, productId)
                .stream().findFirst();
    }

    /** Locks category then product and returns the stock of a product still on sale. */
    Optional<Integer> lockSellableStock(long productId, long categoryId) {
        db.queryForList("SELECT id FROM category WHERE id = ? FOR UPDATE", Long.class, categoryId);
        return db.query("""
                SELECT p.available_stock FROM product p JOIN category c ON c.id = p.category_id
                WHERE p.id = ? AND p.category_id = ? AND p.status = 'ACTIVE' AND c.status = 'ACTIVE'
                FOR UPDATE OF p
                """, (rs, row) -> rs.getInt(1), productId, categoryId).stream().findFirst();
    }

    // ---- changing an existing order ----

    /** Locks the order row. With a customer id, only that customer's order is found. */
    Optional<OrderState> lockOrder(UUID orderId, Long customerId) {
        String owner = customerId == null ? "" : " AND customer_id = ?";
        Object[] args = customerId == null ? new Object[]{orderId} : new Object[]{orderId, customerId};
        return db.query("SELECT status, version FROM customer_order WHERE id = ?" + owner + " FOR UPDATE",
                (rs, row) -> new OrderState(rs.getString(1), rs.getLong(2)), args).stream().findFirst();
    }

    List<StockLine> stockLines(UUID orderId) {
        return db.query("""
                SELECT product_id, sku_snapshot, quantity FROM order_item WHERE order_id = ? ORDER BY product_id
                """, (rs, row) -> new StockLine(rs.getLong(1), rs.getString(2), rs.getInt(3)), orderId);
    }

    Optional<OrderedItem> findItem(UUID orderId, long productId) {
        return db.query("""
                SELECT sku_snapshot, unit_price, quantity FROM order_item WHERE order_id = ? AND product_id = ?
                """, (rs, row) -> new OrderedItem(rs.getString(1), rs.getBigDecimal(2), rs.getInt(3)),
                orderId, productId).stream().findFirst();
    }

    void updateStatus(UUID orderId, String status) {
        db.update("UPDATE customer_order SET status = ?, version = version + 1 WHERE id = ?", status, orderId);
    }

    /** COD is paid when the parcel is delivered. */
    void completeAndMarkPaid(UUID orderId) {
        db.update("""
                UPDATE customer_order SET status = 'COMPLETED', payment_status = 'PAID', paid_at = now(),
                    version = version + 1 WHERE id = ?
                """, orderId);
    }

    void updateItemQuantity(UUID orderId, long productId, int quantity, BigDecimal lineTotal) {
        db.update("UPDATE order_item SET quantity = ?, line_total = ? WHERE order_id = ? AND product_id = ?",
                quantity, lineTotal, orderId, productId);
    }

    void recalculateTotals(UUID orderId) {
        db.update("""
                UPDATE customer_order o SET subtotal = s.total, grand_total = s.total + o.shipping_fee,
                    version = o.version + 1
                FROM (SELECT sum(line_total) AS total FROM order_item WHERE order_id = ?) s
                WHERE o.id = ?
                """, orderId, orderId);
    }

    void insertStatusHistory(UUID orderId, long actor, String action, String fromStatus, String toStatus,
            String reason) {
        db.update("""
                INSERT INTO order_history(order_id, actor_id, action, from_status, to_status, reason)
                VALUES (?, ?, ?, ?, ?, ?)
                """, orderId, actor, action, fromStatus, toStatus, reason);
    }

    void insertQuantityHistory(UUID orderId, long actor, String status, String sku, int delta, String reason) {
        db.update("""
                INSERT INTO order_history(order_id, actor_id, action, from_status, to_status, sku_snapshot,
                    quantity_change, reason)
                VALUES (?, ?, 'QUANTITY_CHANGED', ?, ?, ?, ?, ?)
                """, orderId, actor, status, status, sku, delta, reason);
    }

    // ---- reading orders ----

    long countByCustomer(long customerId) {
        return db.queryForObject("SELECT count(*) FROM customer_order WHERE customer_id = ?", Long.class, customerId);
    }

    List<Summary> findByCustomer(long customerId, int size, long offset) {
        return db.query("SELECT " + FIELDS + """
                 FROM customer_order WHERE customer_id = ?
                 ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """, (rs, row) -> summary(rs), customerId, size, offset);
    }

    /** With a customer id, only that customer's order is found; without one (admin), any order. */
    Optional<OrderDetail> findDetail(UUID orderId, Long customerId) {
        String owner = customerId == null ? "" : " AND customer_id = ?";
        Object[] args = customerId == null ? new Object[]{orderId} : new Object[]{orderId, customerId};
        var headers = db.query("SELECT " + FIELDS + """
                 , recipient_name, phone, address_text FROM customer_order WHERE id = ?
                """ + owner, (rs, row) -> Map.entry(summary(rs),
                new Recipient(rs.getString("recipient_name"), rs.getString("phone"), rs.getString("address_text"))),
                args);
        if (headers.isEmpty()) return Optional.empty();
        var items = db.query("""
                SELECT i.product_id, i.sku_snapshot, i.name_snapshot, i.unit_price, i.quantity, i.line_total
                FROM order_item i WHERE i.order_id = ? ORDER BY i.product_id
                """, (rs, row) -> new Line(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getBigDecimal(4).toPlainString(), rs.getInt(5), rs.getBigDecimal(6).toPlainString()), orderId);
        var order = headers.get(0).getKey();
        return Optional.of(new OrderDetail(order.id(), order.orderCode(), order.status(), order.paymentMethod(),
                order.paymentStatus(), order.subtotal(), order.shippingFee(), order.grandTotal(), order.createdAt(),
                order.paidAt(), order.version(), headers.get(0).getValue(), items));
    }

    AdminPage search(AdminFilter filter, int page, int size) {
        var sql = new StringBuilder(" FROM customer_order o JOIN user_account u ON u.id = o.customer_id WHERE TRUE");
        var args = new ArrayList<Object>();
        if (filter.orderCode() != null && !filter.orderCode().isBlank()) {
            sql.append(" AND strpos(lower(o.order_code), lower(?)) > 0");
            args.add(filter.orderCode().strip());
        }
        if (filter.customer() != null && !filter.customer().isBlank()) {
            sql.append(" AND (strpos(lower(u.email_normalized), lower(?)) > 0"
                    + " OR strpos(lower(u.display_name), lower(?)) > 0)");
            args.add(filter.customer().strip());
            args.add(filter.customer().strip());
        }
        if (filter.status() != null) {
            sql.append(" AND o.status = ?");
            args.add(filter.status());
        }
        if (filter.dateFrom() != null) {
            sql.append(" AND o.created_at >= ?");
            args.add(filter.dateFrom().atStartOfDay(STORE_ZONE).toOffsetDateTime());
        }
        if (filter.dateTo() != null) {
            sql.append(" AND o.created_at < ?");
            args.add(filter.dateTo().plusDays(1).atStartOfDay(STORE_ZONE).toOffsetDateTime());
        }
        long total = db.queryForObject("SELECT count(*)" + sql, Long.class, args.toArray());
        args.add(size);
        args.add((long) page * size);
        var items = db.query("""
                SELECT o.*, u.display_name AS customer_name, u.email_normalized AS customer_email
                """ + sql + " ORDER BY o.created_at DESC, o.id DESC LIMIT ? OFFSET ?", (rs, row) ->
                new AdminEntry(summary(rs), rs.getString("customer_id"),
                        rs.getString("customer_name"), rs.getString("customer_email")), args.toArray());
        return new AdminPage(items, page, size, total, CheckoutDtos.totalPages(total, size));
    }

    private static Summary summary(ResultSet rs) throws SQLException {
        var paidAt = rs.getObject("paid_at", OffsetDateTime.class);
        return new Summary(rs.getString("id"), rs.getString("order_code"), rs.getString("status"),
                rs.getString("payment_method"), rs.getString("payment_status"),
                rs.getBigDecimal("subtotal").toPlainString(), rs.getBigDecimal("shipping_fee").toPlainString(),
                rs.getBigDecimal("grand_total").toPlainString(), rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                paidAt == null ? null : paidAt.toInstant(), rs.getLong("version"));
    }
}
