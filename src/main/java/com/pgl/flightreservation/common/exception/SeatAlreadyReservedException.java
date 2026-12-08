package com.pgl.flightreservation.common.exception;

public class SeatAlreadyReservedException extends DomainException {

    public SeatAlreadyReservedException(String seatNumber, String flightNumber) {
        super("seat-already-reserved", "Seat Already Reserved",
                "Seat %s is already reserved for flight %s".formatted(seatNumber, flightNumber));
    }
}
