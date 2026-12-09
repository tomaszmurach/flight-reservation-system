package com.pgl.flightreservation.passenger.dto;

import com.pgl.flightreservation.passenger.Passenger;

public record PassengerResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phoneNumber) {

    public static PassengerResponse from(Passenger passenger) {
        return new PassengerResponse(
                passenger.getId(),
                passenger.getFirstName(),
                passenger.getLastName(),
                passenger.getEmail(),
                passenger.getPhoneNumber());
    }
}
