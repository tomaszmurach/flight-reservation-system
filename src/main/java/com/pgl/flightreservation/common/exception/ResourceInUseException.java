package com.pgl.flightreservation.common.exception;

public class ResourceInUseException extends DomainException {

    public ResourceInUseException(String resource, Object id, long reservationCount) {
        super("resource-in-use", "Resource In Use",
                "%s with id %s cannot be deleted because it has %d reservation(s)"
                        .formatted(resource, id, reservationCount));
    }
}
