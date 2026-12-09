package com.pgl.flightreservation.flight.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.pgl.flightreservation.flight.Flight;
import com.pgl.flightreservation.flight.TripType;

public record FlightResponse(
        Long id,
        String flightNumber,
        String origin,
        String destination,
        LocalDateTime departureDateTime,
        LocalDateTime returnDepartureDateTime,
        int durationMinutes,
        TripType tripType,
        boolean departed,
        List<String> reservedSeats) {

    public FlightResponse {
        reservedSeats = reservedSeats != null ? List.copyOf(reservedSeats) : List.of();
    }

    public static FlightResponse from(Flight flight, boolean departed, List<String> reservedSeats) {
        return new FlightResponse(
                flight.getId(),
                flight.getFlightNumber(),
                flight.getOrigin(),
                flight.getDestination(),
                flight.getDepartureDateTime(),
                flight.getReturnDepartureDateTime(),
                flight.getDurationMinutes(),
                flight.getTripType(),
                departed,
                reservedSeats);
    }
}
