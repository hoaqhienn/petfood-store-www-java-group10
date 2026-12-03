package vn.edu.dhktpm19att.group10.petfood.cart;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.LongNode;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import vn.edu.dhktpm19att.group10.petfood.cart.CartRepository.Cart;
import vn.edu.dhktpm19att.group10.petfood.cart.CartRepository.Snapshot;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogRepository;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests of the cart rules (BR10), with the Session store and catalog mocked. */
class CartServiceTest {
    CartRepository carts = mock(CartRepository.class);
    CatalogRepository catalog = mock(CatalogRepository.class);
    CartService service = new CartService(carts, catalog);
    HttpSession session = new MockHttpSession();

    private void cart(long revision, Map<String, Integer> quantities) {
        var cart = new Cart("token", revision, new LinkedHashMap<>(quantities));
        when(carts.read(session)).thenReturn(new Snapshot("raw", cart));
        when(carts.replace(eq(session), any(), any())).thenReturn(true);
    }

    private void stock(String id, int available, String price) {
        when(catalog.productsByIds(anyList())).thenReturn(Map.of(id, new CatalogRepository.Product(id, "SKU-" + id,
                "Hạt mèo", "", "CAT", "ADULT", "Brand", 1000, price, available, null, "1", "Hạt")));
    }

    private void assertRejected(Runnable call, int status, String code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(status);
            assertThat(e.code()).isEqualTo(code);
        });
    }

    @Test
    void addingAgainIncreasesTheQuantityAndPricesComeFromTheCatalog() {
        cart(3, Map.of("10", 2));
        stock("10", 9, "120000");

        var view = service.add(session, "10", IntNode.valueOf(3), LongNode.valueOf(3));

        assertThat(view.revision()).isEqualTo(4);
        assertThat(view.items()).singleElement().satisfies(item -> assertThat(item.quantity()).isEqualTo(5));
        assertThat(view.subtotal()).isEqualTo("600000");
        verify(carts).replace(eq(session), any(), eq(new Cart("token", 4, Map.of("10", 5))));
    }

    @Test
    void staleRevisionIsRejectedWithoutWriting() {
        cart(3, Map.of());

        assertRejected(() -> service.add(session, "10", IntNode.valueOf(1), LongNode.valueOf(2)), 409, "CART_CHANGED");
        verify(carts, never()).replace(any(), any(), any());
    }

    @Test
    void aConcurrentWriteBetweenReadAndSaveIsAConflict() {
        cart(3, Map.of());
        stock("10", 9, "120000");
        when(carts.replace(eq(session), any(), any())).thenReturn(false);

        assertRejected(() -> service.add(session, "10", IntNode.valueOf(1), LongNode.valueOf(3)), 409, "CART_CHANGED");
    }

    @Test
    void quantityMustStayBetweenOneAndNinetyNine() {
        cart(0, Map.of("10", 98));
        stock("10", 500, "1000");

        assertRejected(() -> service.add(session, "10", IntNode.valueOf(0), LongNode.valueOf(0)), 422, "INVALID_QUANTITY");
        assertRejected(() -> service.add(session, "10", IntNode.valueOf(2), LongNode.valueOf(0)), 422, "INVALID_QUANTITY");
    }

    @Test
    void cannotAddMoreThanTheStockOrAProductNoLongerSold() {
        cart(0, Map.of());
        stock("10", 2, "1000");
        assertRejected(() -> service.add(session, "10", IntNode.valueOf(3), LongNode.valueOf(0)), 422, "INSUFFICIENT_STOCK");

        when(catalog.productsByIds(anyList())).thenReturn(Map.of());
        assertRejected(() -> service.add(session, "11", IntNode.valueOf(1), LongNode.valueOf(0)), 422, "PRODUCT_UNAVAILABLE");
        verify(carts, never()).replace(any(), any(), any());
    }

    @Test
    void atMostFiftyDifferentProducts() {
        var full = new LinkedHashMap<String, Integer>();
        for (int i = 1; i <= 50; i++) full.put(Integer.toString(i), 1);
        cart(0, full);

        assertRejected(() -> service.add(session, "51", IntNode.valueOf(1), LongNode.valueOf(0)), 422, "CART_LIMIT");
    }

    @Test
    void updatingOrRemovingALineNotInTheCartIsNotFound() {
        cart(0, Map.of("10", 1));

        assertRejected(() -> service.update(session, "11", IntNode.valueOf(1), LongNode.valueOf(0)), 404, "CART_ITEM_NOT_FOUND");
        assertRejected(() -> service.remove(session, "11", 0), 404, "CART_ITEM_NOT_FOUND");
        assertRejected(() -> service.remove(session, "abc", 0), 400, "INVALID_REQUEST");
    }

    @Test
    void removeWritesTheNextRevisionWithoutTheLine() {
        cart(5, Map.of("10", 1, "11", 2));

        service.remove(session, "10", 5);

        verify(carts).replace(eq(session), any(), eq(new Cart("token", 6, Map.of("11", 2))));
        verify(catalog, never()).productsByIds(List.of());
    }
}
