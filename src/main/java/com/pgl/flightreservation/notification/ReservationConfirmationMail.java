package com.pgl.flightreservation.notification;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.pgl.flightreservation.config.ClockConfig;

/**
 * Immutable snapshot of everything needed to send a reservation confirmation. It is assembled inside the
 * reservation transaction, so it can be safely used after commit without touching JPA entities.
 */
public record ReservationConfirmationMail(
        String recipientEmail,
        String passengerFullName,
        String reservationNumber,
        String flightNumber,
        String origin,
        String destination,
        LocalDateTime departureDateTime,
        String seatNumber) {

    private static final DateTimeFormatter DEPARTURE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public String subject() {
        return "Flight Reservation Confirmation - %s (%s)".formatted(reservationNumber, flightNumber);
    }

    public String body() {
        return """
                Dear %s,

                Your flight reservation has been confirmed.

                Reservation number: %s
                Flight number: %s
                Departure: %s (%s)
                Route: %s → %s
                Seat: %s

                Thank you for flying with us.
                """.formatted(passengerFullName, reservationNumber, flightNumber,
                DEPARTURE_FORMAT.format(departureDateTime), ClockConfig.APP_ZONE.getId(), origin, destination,
                seatNumber);
    }
}
