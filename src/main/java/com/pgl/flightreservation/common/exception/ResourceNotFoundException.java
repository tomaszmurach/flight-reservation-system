package com.pgl.flightreservation.common.exception;

public class ResourceNotFoundException extends DomainException {

    public ResourceNotFoundException(String resource, Object id) {
        super("resource-not-found", "Resource Not Found",
                "%s with id %s not found".formatted(resource, id));
    }
}
