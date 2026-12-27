package com.javablocks.marketplace;

/** Domain error with a stable code that API layers map to HTTP status codes. */
public class MarketplaceException extends RuntimeException {
    public enum Code { VALIDATION, NOT_FOUND, CONFLICT, UNAUTHORIZED, FORBIDDEN, INSUFFICIENT_FUNDS }

    private final Code code;

    public MarketplaceException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public MarketplaceException(Code code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
