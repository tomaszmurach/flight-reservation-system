package com.pgl.flightreservation.reservation.dto;

import java.time.LocalDateTime;

import com.pgl.flightreservation.flight.Flight;
import com.pgl.flightreservation.passenger.Passenger;
import com.pgl.flightreservation.reservation.Reservation;

public record ReservationResponse(
        Long id,
        String reservationNumber,
        Long flightId,
        String flightNumber,
        String origin,
        String destination,
        LocalDateTime departureDateTime,
        String seatNumber,
        Long passengerId,
        String passengerFullName,
        String passengerEmail,
        String passengerPhoneNumber,
        boolean departed) {

    public static ReservationResponse from(Reservation reservation, boolean departed) {
        Flight flight = reservation.getFlight();
        Passenger passenger = reservation.getPassenger();
        return new ReservationResponse(
                reservation.getId(),
                reservation.getReservationNumber(),
                flight.getId(),
                flight.getFlightNumber(),
                flight.getOrigin(),
                flight.getDestination(),
                flight.getDepartureDateTime(),
                reservation.getSeatNumber(),
                passenger.getId(),
                passenger.getFirstName() + " " + passenger.getLastName(),
                passenger.getEmail(),
                passenger.getPhoneNumber(),
                departed);
    }
}
