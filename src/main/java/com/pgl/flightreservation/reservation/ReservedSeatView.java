package com.pgl.flightreservation.reservation;

/**
 * Projection of a reserved seat used to build seat lists of many flights with a single query.
 */
public interface ReservedSeatView {

    Long getFlightId();

    String getSeatNumber();
}
