package com.pgl.flightreservation.common.exception;

public class BusinessValidationException extends DomainException {

    public BusinessValidationException(String message) {
        super("business-validation-failed", "Business Validation Failed", message);
    }
}
