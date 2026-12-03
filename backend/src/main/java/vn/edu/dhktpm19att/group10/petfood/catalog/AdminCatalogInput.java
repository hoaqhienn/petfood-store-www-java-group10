package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/**
 * Reads admin catalog JSON bodies field by field against a whitelist, so a client cannot mass-assign stock,
 * ids or audit columns. Every failure is a 422 INVALID_INPUT with a readable message.
 */
final class AdminCatalogInput {
    static final Set<String> STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> SPECIES = Set.of("DOG", "CAT", "BOTH");
    static final Set<String> LIFE_STAGES = Set.of("JUNIOR", "ADULT", "SENIOR", "ALL");
    private static final BigDecimal MAX_PRICE = new BigDecimal("999999999999");

    private AdminCatalogInput() {}

    static void whitelist(JsonNode body, Set<String> allowed) {
        if (body == null || !body.isObject()) throw invalid("Nội dung phải là object JSON.");
        var names = body.fieldNames();
        while (names.hasNext()) {
            String field = names.next();
            if (!allowed.contains(field)) throw invalid("Không được gửi trường " + field + ".");
        }
    }

    static String text(JsonNode body, String field, int min, int max, boolean required) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull()) {
            if (required) throw invalid("Thiếu " + field + ".");
            return null;
        }
        if (!value.isTextual()) throw invalid(field + " phải là chuỗi.");
        String text = value.asText().strip();
        if (text.length() < min || text.length() > max) {
            throw invalid(field + " phải có từ " + min + " đến " + max + " ký tự.");
        }
        return text;
    }

    static String choice(JsonNode body, String field, Set<String> values, boolean required) {
        String value = text(body, field, 1, 20, required);
        if (value != null && !values.contains(value)) throw invalid(field + " không hợp lệ.");
        return value;
    }

    static String slug(JsonNode body) {
        String value = text(body, "slug", 1, 80, true);
        if (!value.matches("[a-z0-9]+(-[a-z0-9]+)*")) {
            throw invalid("slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang.");
        }
        return value;
    }

    /** SKUs are stored upper-case, so uniqueness ignores case. */
    static String sku(JsonNode body) {
        String value = text(body, "sku", 1, 64, true);
        if (!value.matches("[A-Za-z0-9._-]+")) throw invalid("sku chỉ gồm chữ, số, dấu chấm, gạch dưới, gạch ngang.");
        return value.toUpperCase(Locale.ROOT);
    }

    static String imageUrl(JsonNode body) {
        String value = text(body, "imageUrl", 0, 500, false);
        if (value == null || value.isEmpty()) return null;
        if (!value.matches("(https?://|/)[^\\s]+")) throw invalid("imageUrl phải là đường dẫn http(s) hoặc bắt đầu bằng /.");
        return value;
    }

    static int integer(JsonNode body, String field, int min, int max) {
        JsonNode value = body.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()
                || value.intValue() < min || value.intValue() > max) {
            throw invalid(field + " phải là số nguyên từ " + min + " đến " + max + ".");
        }
        return value.intValue();
    }

    static long positiveLong(JsonNode body, String field) {
        JsonNode value = body.get(field);
        String text = value == null ? "" : value.isIntegralNumber() ? value.asText() : value.isTextual() ? value.asText() : "";
        if (!text.matches("[1-9][0-9]{0,17}")) throw invalid(field + " không hợp lệ.");
        return Long.parseLong(text);
    }

    /** Whole VND above zero. */
    static BigDecimal price(JsonNode body) {
        JsonNode value = body.get("price");
        String text = value == null ? "" : value.isIntegralNumber() || value.isTextual() ? value.asText().strip() : "";
        if (!text.matches("[1-9][0-9]{0,11}")) throw invalid("price phải là số nguyên VND lớn hơn 0.");
        BigDecimal price = new BigDecimal(text);
        if (price.compareTo(MAX_PRICE) > 0) throw invalid("price vượt giới hạn.");
        return price;
    }

    static long version(JsonNode body) {
        JsonNode value = body == null ? null : body.get("version");
        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 0) {
            throw invalid("Thiếu version hợp lệ.");
        }
        return value.longValue();
    }

    /** An id that cannot exist is reported as not found. */
    static long id(String value, String notFoundCode) {
        if (!value.matches("[1-9][0-9]{0,17}")) throw new ApiException(404, notFoundCode, "Không tìm thấy dữ liệu.");
        return Long.parseLong(value);
    }

    static ApiException invalid(String message) {
        return new ApiException(422, "INVALID_INPUT", message);
    }
}
