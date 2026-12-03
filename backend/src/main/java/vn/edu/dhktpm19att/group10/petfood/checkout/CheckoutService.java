package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.cart.CartRepository;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogRepository;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.*;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.tracking.TrackingService;

/** Quotes the cart and turns a quote into a COD order (BR11–BR14). */
@Service
class CheckoutService {
    private static final Duration QUOTE_TTL = Duration.ofMinutes(10);

    private final AccountAccess access;
    private final CartRepository carts;
    private final CatalogRepository catalog;
    private final QuoteRepository quotes;
    private final OrderRepository orders;
    private final ObjectMapper json;
    private final TrackingService tracking;

    CheckoutService(AccountAccess access, CartRepository carts, CatalogRepository catalog, QuoteRepository quotes,
            OrderRepository orders, ObjectMapper json, TrackingService tracking) {
        this.access = access;
        this.carts = carts;
        this.catalog = catalog;
        this.quotes = quotes;
        this.orders = orders;
        this.json = json;
        this.tracking = tracking;
    }

    /** Prices the Session cart from the database; the client never supplies a price. */
    public Quote preview(Authentication auth, long cartRevision, HttpSession session) {
        long actor = access.requireActiveBuyer(auth, "Tài khoản không thể đặt hàng.");
        var cart = carts.readCart(session);
        if (cart.revision() != cartRevision) throw reject(409, "CART_CHANGED", "Giỏ hàng đã thay đổi.");
        if (cart.quantities().isEmpty()) throw reject(422, "CART_EMPTY", "Giỏ hàng đang trống.");

        var products = catalog.productsByIds(cart.quantities().keySet().stream().map(Long::valueOf).toList());
        var lines = new ArrayList<QuoteLine>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (var entry : cart.quantities().entrySet()) {
            var product = products.get(entry.getKey());
            if (product == null) throw reject(422, "PRODUCT_UNAVAILABLE", "Giỏ có sản phẩm không còn bán.");
            if (product.availableStock() < entry.getValue()) {
                throw reject(422, "INSUFFICIENT_STOCK", "Giỏ có sản phẩm không đủ tồn kho.");
            }
            BigDecimal lineTotal = new BigDecimal(product.price()).multiply(BigDecimal.valueOf(entry.getValue()));
            lines.add(new QuoteLine(product.id(), product.sku(), product.name(),
                    entry.getValue(), product.price(), lineTotal.toPlainString()));
            subtotal = subtotal.add(lineTotal);
        }

        String quoteToken = UUID.randomUUID().toString();
        String amount = subtotal.toPlainString();
        var quote = new Quote(quoteToken, cart.cartToken(), cart.revision(), Instant.now().plus(QUOTE_TTL),
                lines, amount, "0", amount, "COD");
        quotes.save(quoteToken, new StoredQuote(Long.toString(actor), quote), QUOTE_TTL);
        return quote;
    }

    /**
     * Places the order in one transaction. The same Idempotency-Key with the same body returns the first order;
     * with a different body it is rejected. Stock is re-checked under row locks so it never goes negative.
     */
    @Transactional
    public Placement place(Authentication auth, String key, OrderRequest body, HttpSession session) {
        // Serialize orders for one customer, including requests using the same key.
        long actor = access.lockActiveBuyer(auth, "Tài khoản không thể đặt hàng.");
        String fingerprint = fingerprint(body);
        var replay = orders.findReplay(actor, key);
        if (replay.isPresent()) {
            if (!fingerprint.equals(replay.get().fingerprint())) {
                throw reject(409, "IDEMPOTENCY_CONFLICT", "Khóa đã dùng cho yêu cầu khác.");
            }
            return new Placement(replay.get().order(), true);
        }

        var quote = readQuote(actor, body);
        var cart = carts.readCart(session);
        if (!cart.cartToken().equals(body.cartToken()) || cart.revision() != body.cartRevision()) {
            throw reject(409, "CART_CHANGED", "Giỏ hàng đã thay đổi.");
        }
        var ids = quote.items().stream().map(line -> Long.valueOf(line.productId())).toList();
        var categories = orders.categoryIdsOf(ids);
        if (categories.isEmpty()) throw unavailableProduct();
        orders.lockCategoriesThenProducts(categories, ids);

        for (var line : quote.items()) {
            var current = orders.sellableStock(Long.parseLong(line.productId())).orElseThrow(this::unavailableProduct);
            if (!categories.contains(current.categoryId())) {
                throw reject(409, "PRODUCT_UNAVAILABLE", "Danh mục đã đổi. Hãy xem lại báo giá.");
            }
            if (current.price().compareTo(new BigDecimal(line.unitPrice())) != 0) {
                throw reject(409, "PRICE_CHANGED", "Giá sản phẩm đã thay đổi.");
            }
            if (current.quantity() < line.quantity()) {
                throw reject(422, "INSUFFICIENT_STOCK", "Sản phẩm không đủ tồn kho.");
            }
        }
        if (!quote.expiresAt().isAfter(Instant.now())) throw expiredQuote();
        return new Placement(insert(actor, key, fingerprint, body, quote), false);
    }

    /**
     * Runs after {@link #place} has committed: a failed cart cleanup must not turn a committed order into a
     * failed one, and only a new order is tracked, once (BR25).
     */
    public void afterPlaced(Placement placement, OrderRequest body, Authentication auth, HttpSession session) {
        try {
            carts.clearIfCurrent(session, body.cartToken(), body.cartRevision());
        } catch (DataAccessException exception) {
            // The same request can retry cleanup without creating a second order.
        }
        if (!placement.replay()) tracking.serverEvent(session, auth, "order_placed", java.util.Map.of());
    }

    private Quote readQuote(long actor, OrderRequest body) {
        var stored = quotes.find(body.quoteToken()).orElseThrow(CheckoutService::expiredQuote);
        var quote = stored.quote();
        if (!Long.toString(actor).equals(stored.customerId()) || !quote.expiresAt().isAfter(Instant.now())) {
            throw expiredQuote();
        }
        if (!quote.cartToken().equals(body.cartToken()) || quote.cartRevision() != body.cartRevision()) {
            throw reject(409, "CART_CHANGED", "Báo giá không khớp giỏ hàng.");
        }
        return quote;
    }

    private PlacedOrder insert(long actor, String key, String fingerprint, OrderRequest body, Quote quote) {
        UUID id = UUID.randomUUID();
        String code = "PF-" + id;
        orders.insertOrder(id, code, actor, body.recipient(), quote);
        orders.insertCheckoutRequest(actor, key, fingerprint, body, id);
        for (var line : quote.items()) {
            long product = Long.parseLong(line.productId());
            orders.insertItem(id, line);
            orders.changeStock(product, -line.quantity());
            orders.insertMovement(product, line.sku(), id, actor, -line.quantity(), "ORDER_PLACED");
        }
        orders.insertPlacedHistoryAndNotification(id, actor, code);
        return new PlacedOrder(id.toString(), code, "PENDING", "COD", "UNPAID", quote.grandTotal());
    }

    private String fingerprint(OrderRequest body) {
        try {
            byte[] bytes = json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (JsonProcessingException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private ApiException unavailableProduct() {
        return reject(422, "PRODUCT_UNAVAILABLE", "Sản phẩm không còn bán.");
    }

    private static ApiException expiredQuote() {
        return reject(409, "QUOTE_EXPIRED", "Báo giá đã hết hiệu lực.");
    }

    private static ApiException reject(int status, String code, String message) {
        return new ApiException(status, code, message);
    }
}
