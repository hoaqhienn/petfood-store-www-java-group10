package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.math.BigDecimal;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unit tests of the admin catalog body reader: every bad field is a 422 INVALID_INPUT, bad ids are a 404. */
class AdminCatalogInputTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode body(String json) {
        try {
            return JSON.readTree(json);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static void assertInvalid(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(422);
            assertThat(e.code()).isEqualTo("INVALID_INPUT");
        });
    }

    @Test
    void nonObjectBodiesAndUnknownFieldsAreRejected() {
        Set<String> allowed = Set.of("name", "slug");
        assertInvalid(() -> AdminCatalogInput.whitelist(null, allowed));
        assertInvalid(() -> AdminCatalogInput.whitelist(body("[]"), allowed));
        assertInvalid(() -> AdminCatalogInput.whitelist(body("\"text\""), allowed));
        // Stock, ids and audit columns cannot be mass-assigned.
        assertInvalid(() -> AdminCatalogInput.whitelist(body("{\"name\":\"A\",\"availableStock\":5}"), allowed));
        assertInvalid(() -> AdminCatalogInput.whitelist(body("{\"id\":1}"), allowed));
    }

    @Test
    void textMustBePresentAStringAndWithinLength() {
        assertInvalid(() -> AdminCatalogInput.text(body("{}"), "name", 1, 10, true));
        assertInvalid(() -> AdminCatalogInput.text(body("{\"name\":null}"), "name", 1, 10, true));
        assertInvalid(() -> AdminCatalogInput.text(body("{\"name\":42}"), "name", 1, 10, true));
        assertInvalid(() -> AdminCatalogInput.text(body("{\"name\":\"   \"}"), "name", 1, 10, true));
        assertInvalid(() -> AdminCatalogInput.text(body("{\"name\":\"" + "x".repeat(11) + "\"}"), "name", 1, 10, true));
        assertThat(AdminCatalogInput.text(body("{}"), "name", 1, 10, false)).isNull();
        assertThat(AdminCatalogInput.text(body("{\"name\":\"  Mèo  \"}"), "name", 1, 10, true)).isEqualTo("Mèo");
    }

    @Test
    void choicesOutsideTheListAreRejected() {
        assertInvalid(() -> AdminCatalogInput.choice(body("{\"species\":\"BIRD\"}"), "species",
                AdminCatalogInput.SPECIES, true));
        assertInvalid(() -> AdminCatalogInput.choice(body("{\"status\":\"active\"}"), "status",
                AdminCatalogInput.STATUSES, true));
        assertThat(AdminCatalogInput.choice(body("{}"), "status", AdminCatalogInput.STATUSES, false)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hat-Cho", "hat cho", "hat--cho", "-hat", "hat-", "hạt"})
    void malformedSlugsAreRejected(String slug) {
        assertInvalid(() -> AdminCatalogInput.slug(body("{\"slug\":\"" + slug + "\"}")));
    }

    @Test
    void skuAllowsOnlySafeCharactersAndIsUpperCased() {
        assertInvalid(() -> AdminCatalogInput.sku(body("{\"sku\":\"SKU 01\"}")));
        assertInvalid(() -> AdminCatalogInput.sku(body("{\"sku\":\"SKU/01\"}")));
        assertThat(AdminCatalogInput.sku(body("{\"sku\":\"dog-food.1_a\"}"))).isEqualTo("DOG-FOOD.1_A");
    }

    @Test
    void imageUrlMustBeHttpOrARootPath() {
        assertInvalid(() -> AdminCatalogInput.imageUrl(body("{\"imageUrl\":\"javascript:alert(1)\"}")));
        assertInvalid(() -> AdminCatalogInput.imageUrl(body("{\"imageUrl\":\"ftp://x/y.png\"}")));
        assertInvalid(() -> AdminCatalogInput.imageUrl(body("{\"imageUrl\":\"/a b.png\"}")));
        assertThat(AdminCatalogInput.imageUrl(body("{\"imageUrl\":\"\"}"))).isNull();
        assertThat(AdminCatalogInput.imageUrl(body("{\"imageUrl\":\"/images/a.png\"}"))).isEqualTo("/images/a.png");
    }

    @Test
    void integersMustBeWholeAndInRange() {
        assertInvalid(() -> AdminCatalogInput.integer(body("{}"), "weightGrams", 1, 100));
        assertInvalid(() -> AdminCatalogInput.integer(body("{\"weightGrams\":\"5\"}"), "weightGrams", 1, 100));
        assertInvalid(() -> AdminCatalogInput.integer(body("{\"weightGrams\":1.5}"), "weightGrams", 1, 100));
        assertInvalid(() -> AdminCatalogInput.integer(body("{\"weightGrams\":0}"), "weightGrams", 1, 100));
        assertInvalid(() -> AdminCatalogInput.integer(body("{\"weightGrams\":101}"), "weightGrams", 1, 100));
        assertInvalid(() -> AdminCatalogInput.integer(body("{\"weightGrams\":9999999999}"), "weightGrams", 1, 100));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1000", "10.5", "\"1e5\"", "\"\"", "true", "1000000000000"})
    void priceMustBeWholeVndAboveZeroAndBelowTheLimit(String price) {
        assertInvalid(() -> AdminCatalogInput.price(body("{\"price\":" + price + "}")));
    }

    @Test
    void priceAcceptsNumbersAndNumericStrings() {
        assertThat(AdminCatalogInput.price(body("{\"price\":125000}"))).isEqualByComparingTo(new BigDecimal(125000));
        assertThat(AdminCatalogInput.price(body("{\"price\":\" 125000 \"}"))).isEqualByComparingTo(new BigDecimal(125000));
    }

    @Test
    void categoryIdAndVersionMustBeValid() {
        assertInvalid(() -> AdminCatalogInput.positiveLong(body("{}"), "categoryId"));
        assertInvalid(() -> AdminCatalogInput.positiveLong(body("{\"categoryId\":0}"), "categoryId"));
        assertInvalid(() -> AdminCatalogInput.positiveLong(body("{\"categoryId\":\"abc\"}"), "categoryId"));
        assertInvalid(() -> AdminCatalogInput.version(null));
        assertInvalid(() -> AdminCatalogInput.version(body("{}")));
        assertInvalid(() -> AdminCatalogInput.version(body("{\"version\":-1}")));
        assertInvalid(() -> AdminCatalogInput.version(body("{\"version\":\"0\"}")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc", "1.0", "", "1234567890123456789"})
    void idsThatCannotExistAreNotFound(String id) {
        assertThatThrownBy(() -> AdminCatalogInput.id(id, "PRODUCT_NOT_FOUND"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(404);
                    assertThat(e.code()).isEqualTo("PRODUCT_NOT_FOUND");
                });
    }
}
