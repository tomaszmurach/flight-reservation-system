package com.pgl.flightreservation.flight.dto;

import java.time.LocalDateTime;
import java.util.Locale;

import com.pgl.flightreservation.flight.TripType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Payload for creating or updating a flight. Input is normalized in the compact constructor (during JSON
 * deserialization, before Bean Validation runs): text fields are trimmed and the flight number is upper-cased.
 * Cross-field rules (origin vs destination, return departure for round trips) are enforced by the service.
 */
public record FlightRequest(
        @NotBlank
        @Pattern(regexp = FLIGHT_NUMBER_REGEX, message = "must consist of 2 to 10 letters or digits")
        String flightNumber,

        @NotBlank
        @Size(max = 100)
        String origin,

        @NotBlank
        @Size(max = 100)
        String destination,

        @NotNull
        LocalDateTime departureDateTime,

        LocalDateTime returnDepartureDateTime,

        @NotNull
        @Min(15)
        @Max(1440)
        Integer durationMinutes,

        @NotNull
        TripType tripType) {

    static final String FLIGHT_NUMBER_REGEX = "^[A-Z0-9]{2,10}$";

    public FlightRequest {
        flightNumber = flightNumber != null ? flightNumber.strip().toUpperCase(Locale.ROOT) : null;
        origin = strip(origin);
        destination = strip(destination);
    }

    private static String strip(String value) {
        return value != null ? value.strip() : null;
    }
}
