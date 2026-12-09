package com.pgl.flightreservation.passenger.dto;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Payload for creating or updating a passenger. Input is normalized in the compact constructor (during JSON
 * deserialization, before Bean Validation runs): all fields are trimmed and the email is lower-cased.
 */
public record PassengerRequest(
        @NotBlank
        @Size(min = 2, max = 100)
        String firstName,

        @NotBlank
        @Size(min = 2, max = 100)
        String lastName,

        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotBlank
        @Pattern(regexp = PHONE_NUMBER_REGEX, message = "must contain 7 to 15 digits and only digits, spaces, "
                + "'+', '-', '(' or ')'")
        String phoneNumber) {

    static final String PHONE_NUMBER_REGEX = "^(?=(?:\\D*\\d){7,15}\\D*$)\\+?[0-9\\s\\-()]{7,20}$";

    public PassengerRequest {
        firstName = strip(firstName);
        lastName = strip(lastName);
        email = email != null ? email.strip().toLowerCase(Locale.ROOT) : null;
        phoneNumber = strip(phoneNumber);
    }

    private static String strip(String value) {
        return value != null ? value.strip() : null;
    }
}
