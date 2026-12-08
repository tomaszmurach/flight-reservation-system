package com.pgl.flightreservation.common.exception;

public class DuplicateResourceException extends DomainException {

    public DuplicateResourceException(String resource, String field, Object value) {
        super("duplicate-resource", "Duplicate Resource",
                "%s with %s '%s' already exists".formatted(resource, field, value));
    }
}
