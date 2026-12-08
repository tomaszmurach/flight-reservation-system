package com.pgl.flightreservation.common.exception;

/**
 * Base class for business exceptions translated into RFC 7807 responses by {@link GlobalExceptionHandler}.
 * The error code becomes the problem type URI suffix ({@code urn:pgl:error:<errorCode>}).
 */
public abstract class DomainException extends RuntimeException {

    private final String errorCode;
    private final String title;

    protected DomainException(String errorCode, String title, String message) {
        super(message);
        this.errorCode = errorCode;
        this.title = title;
    }

    public String errorCode() {
        return errorCode;
    }

    public String title() {
        return title;
    }
}
