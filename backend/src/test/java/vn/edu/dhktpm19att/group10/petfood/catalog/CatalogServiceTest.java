package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogService.ProductFilter;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests of the public catalog: bad filters are a 400 and never reach the database. */
class CatalogServiceTest {
    CatalogRepository catalog = mock(CatalogRepository.class);
    CatalogService service = new CatalogService(catalog);

    private static ProductFilter filter(String q, Long categoryId, String species, String lifeStage,
            String minPrice, String maxPrice, int page, int size, String sort) {
        return new ProductFilter(q, categoryId, species, lifeStage,
                minPrice == null ? null : new BigDecimal(minPrice), maxPrice == null ? null : new BigDecimal(maxPrice),
                page, size, sort);
    }

    private static ProductFilter valid() {
        return filter("", null, "", "", null, null, 0, 12, "name,asc");
    }

    private void assertInvalidQuery(ProductFilter f) {
        assertThatThrownBy(() -> service.products(f)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(400);
            assertThat(e.code()).isEqualTo("INVALID_QUERY");
        });
    }

    @Test
    void invalidPagingAndSearchAreRejected() {
        assertInvalidQuery(filter("", null, "", "", null, null, -1, 12, "name,asc"));
        assertInvalidQuery(filter("", null, "", "", null, null, 0, 0, "name,asc"));
        assertInvalidQuery(filter("", null, "", "", null, null, 0, 101, "name,asc"));
        assertInvalidQuery(filter("x".repeat(201), null, "", "", null, null, 0, 12, "name,asc"));
        assertInvalidQuery(filter("", null, "", "", null, null, 0, 12, "stock,desc"));
        assertInvalidQuery(filter("", null, "", "", null, null, 0, 12, "name"));
        verify(catalog, never()).products(anyString(), any(), anyString(), anyString(), any(), any(), anyInt(),
                anyInt(), anyString());
    }

    @Test
    void unknownFilterValuesAreRejectedInsteadOfReturningAnEmptyPage() {
        assertInvalidQuery(filter("", null, "BIRD", "", null, null, 0, 12, "name,asc"));
        assertInvalidQuery(filter("", null, "dog", "", null, null, 0, 12, "name,asc"));
        assertInvalidQuery(filter("", null, "", "PUPPY", null, null, 0, 12, "name,asc"));
        assertInvalidQuery(filter("", 0L, "", "", null, null, 0, 12, "name,asc"));
    }

    @Test
    void invalidPriceRangesAreRejected() {
        assertInvalidQuery(filter("", null, "", "", "-1", null, 0, 12, "name,asc"));
        assertInvalidQuery(filter("", null, "", "", null, "10.5", 0, 12, "name,asc"));
        assertInvalidQuery(filter("", null, "", "", "1" + "0".repeat(18), null, 0, 12, "name,asc"));
        assertInvalidQuery(filter("", null, "", "", "200000", "100000", 0, 12, "name,asc"));
    }

    @Test
    void aValidFilterReachesTheRepository() {
        when(catalog.products("", null, "", "", null, null, 0, 12, "name,asc"))
                .thenReturn(new CatalogRepository.Found(List.of(), 0));
        assertThat(service.products(valid()).items()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5", "abc", "1.5", "", "99999999999999999999"})
    void malformedProductIdsAreNotFoundWithoutAQuery(String id) {
        assertThatThrownBy(() -> service.product(id)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(404);
            assertThat(e.code()).isEqualTo("PRODUCT_NOT_FOUND");
        });
        verify(catalog, never()).product(anyLong());
    }

    @Test
    void hiddenOrMissingProductIsNotFound() {
        when(catalog.product(42)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.product("42")).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.code()).isEqualTo("PRODUCT_NOT_FOUND"));
    }
}
