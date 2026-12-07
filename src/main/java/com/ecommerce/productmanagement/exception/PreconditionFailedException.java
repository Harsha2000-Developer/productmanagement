package com.ecommerce.productmanagement.exception;

/**
 * The client's {@code If-Match} version no longer matches the stored resource. Mapped to HTTP 412.
 */
public final class PreconditionFailedException extends BusinessException {

    /**
     * Creates the exception.
     *
     * @param code stable error code
     * @param message description safe to show to clients
     */
    public PreconditionFailedException(String code, String message) {
        super(code, message);
    }
}
