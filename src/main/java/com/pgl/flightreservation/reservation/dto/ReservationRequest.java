package com.pgl.flightreservation.reservation.dto;

import java.util.Locale;

import com.pgl.flightreservation.flight.CabinLayout;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Payload for creating or updating a reservation. The seat number is normalized in the compact constructor
 * (during JSON deserialization, before Bean Validation runs): it is trimmed and upper-cased.
 */
public record ReservationRequest(
        @NotNull
        Long flightId,

        @NotNull
        Long passengerId,

        @NotBlank
        @Pattern(regexp = CabinLayout.SEAT_NUMBER_REGEX, message = "must be a valid seat number from 1A to 20F")
        String seatNumber) {

    public ReservationRequest {
        seatNumber = seatNumber != null ? seatNumber.strip().toUpperCase(Locale.ROOT) : null;
    }
}
