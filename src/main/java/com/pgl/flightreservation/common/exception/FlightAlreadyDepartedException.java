package com.pgl.flightreservation.common.exception;

public class FlightAlreadyDepartedException extends DomainException {

    public FlightAlreadyDepartedException(String flightNumber) {
        super("flight-already-departed", "Flight Already Departed",
                "Flight %s has already departed".formatted(flightNumber));
    }
}
