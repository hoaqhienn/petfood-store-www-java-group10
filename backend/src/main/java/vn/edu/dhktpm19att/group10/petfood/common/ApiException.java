package vn.edu.dhktpm19att.group10.petfood.common;

/**
 * A business rule rejected the request. Services throw it; {@link ApiExceptionHandler} turns it into the
 * standard error body, so services never build HTTP responses themselves.
 */
public class ApiException extends RuntimeException {
    private final int status;
    private final String code;

    public ApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }
}
