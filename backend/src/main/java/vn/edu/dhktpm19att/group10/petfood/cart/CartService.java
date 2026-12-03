package vn.edu.dhktpm19att.group10.petfood.cart;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogRepository;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/**
 * Cart rules (BR10): at most 50 different products, 1–99 of each, never more than the current stock. Every write
 * names the revision it was based on, so a stale tab gets 409 CART_CHANGED instead of overwriting.
 */
@Service
class CartService {
    private final CartRepository carts;
    private final CatalogRepository catalog;

    CartService(CartRepository carts, CatalogRepository catalog) {
        this.carts = carts;
        this.catalog = catalog;
    }

    record Item(String productId, int quantity, String name, String unitPrice, Integer availableStock,
            String availabilityError) {}
    record CartView(String cartToken, long revision, List<Item> items, String subtotal) {}

    CartView get(HttpSession session) {
        return view(carts.read(session).cart());
    }

    /** Adds to the quantity already in the cart. */
    CartView add(HttpSession session, String productId, JsonNode quantity, JsonNode expectedRevision) {
        return change(session, productId, quantity(quantity), revision(expectedRevision), true);
    }

    /** Sets the quantity of a line already in the cart. */
    CartView update(HttpSession session, String productId, JsonNode quantity, JsonNode expectedRevision) {
        return change(session, productId, quantity(quantity), revision(expectedRevision), false);
    }

    void remove(HttpSession session, String productId, long expectedRevision) {
        productId(productId);
        var previous = read(session, expectedRevision);
        var items = new LinkedHashMap<>(previous.cart().quantities());
        if (items.remove(productId) == null) throw missingItem();
        save(session, previous, next(previous.cart(), items));
    }

    private CartView change(HttpSession session, String id, int quantity, long expectedRevision, boolean add) {
        productId(id);
        var previous = read(session, expectedRevision);
        var items = new LinkedHashMap<>(previous.cart().quantities());
        if (!add && !items.containsKey(id)) throw missingItem();
        if (!items.containsKey(id) && items.size() >= 50) {
            throw new ApiException(422, "CART_LIMIT", "Giỏ hàng đã có 50 sản phẩm khác nhau.");
        }
        int total = add ? items.getOrDefault(id, 0) + quantity : quantity;
        if (total > 99) throw invalidQuantity();
        items.put(id, total);
        var next = next(previous.cart(), items);
        CartView response = view(next);
        var item = response.items().stream().filter(line -> line.productId().equals(id)).findFirst().orElseThrow();
        if ("PRODUCT_UNAVAILABLE".equals(item.availabilityError())) {
            throw new ApiException(422, "PRODUCT_UNAVAILABLE", "Sản phẩm không còn bán.");
        }
        if ("INSUFFICIENT_STOCK".equals(item.availabilityError())) {
            throw new ApiException(422, "INSUFFICIENT_STOCK", "Số lượng vượt quá tồn kho hiện tại.");
        }
        save(session, previous, next);
        return response;
    }

    private CartRepository.Snapshot read(HttpSession session, long expectedRevision) {
        if (expectedRevision < 0) throw invalidRequest();
        var snapshot = carts.read(session);
        if (snapshot.cart().revision() != expectedRevision) throw changed();
        return snapshot;
    }

    private void save(HttpSession session, CartRepository.Snapshot previous, CartRepository.Cart next) {
        if (!carts.replace(session, previous, next)) throw changed();
    }

    private static CartRepository.Cart next(CartRepository.Cart cart, Map<String, Integer> items) {
        return new CartRepository.Cart(cart.cartToken(), cart.revision() + 1, items);
    }

    /** Prices come from the catalog on every read; the cart stores only ids and quantities. */
    private CartView view(CartRepository.Cart cart) {
        var products = catalog.productsByIds(cart.quantities().keySet().stream().map(Long::valueOf).toList());
        var items = cart.quantities().entrySet().stream().map(entry -> {
            var product = products.get(entry.getKey());
            int quantity = entry.getValue();
            if (product == null) {
                return new Item(entry.getKey(), quantity, null, null, null, "PRODUCT_UNAVAILABLE");
            }
            String availability = quantity > product.availableStock() ? "INSUFFICIENT_STOCK" : null;
            return new Item(entry.getKey(), quantity, product.name(), product.price(), product.availableStock(), availability);
        }).toList();
        BigDecimal subtotal = items.stream().filter(item -> item.unitPrice() != null)
                .map(item -> new BigDecimal(item.unitPrice()).multiply(BigDecimal.valueOf(item.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartView(cart.cartToken(), cart.revision(), items, subtotal.toPlainString());
    }

    private static long productId(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) throw invalidRequest();
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw invalidRequest();
        }
    }

    private static int quantity(JsonNode value) {
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()
                || value.intValue() < 1 || value.intValue() > 99) throw invalidQuantity();
        return value.intValue();
    }

    private static long revision(JsonNode value) {
        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong()) throw invalidRequest();
        return value.longValue();
    }

    private static ApiException invalidQuantity() {
        return new ApiException(422, "INVALID_QUANTITY", "Số lượng phải là số nguyên từ 1 đến 99.");
    }

    static ApiException invalidRequest() {
        return new ApiException(400, "INVALID_REQUEST", "Thông tin giỏ hàng không hợp lệ.");
    }

    private static ApiException missingItem() {
        return new ApiException(404, "CART_ITEM_NOT_FOUND", "Sản phẩm không có trong giỏ.");
    }

    private static ApiException changed() {
        return new ApiException(409, "CART_CHANGED", "Giỏ hàng đã thay đổi. Hãy tải lại giỏ.");
    }
}
