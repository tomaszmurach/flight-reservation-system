package com.pgl.flightreservation.flight.dto;

import java.util.List;

import com.pgl.flightreservation.flight.CabinLayout;

public record FlightSeatsResponse(
        List<Integer> rows,
        List<String> columns,
        List<String> reservedSeats,
        int availableSeatsCount) {

    public FlightSeatsResponse {
        rows = immutableCopy(rows);
        columns = immutableCopy(columns);
        reservedSeats = immutableCopy(reservedSeats);
    }

    public static FlightSeatsResponse of(List<String> reservedSeats) {
        List<String> seats = immutableCopy(reservedSeats);
        return new FlightSeatsResponse(
                CabinLayout.ROWS,
                CabinLayout.COLUMNS,
                seats,
                CabinLayout.SEAT_COUNT - seats.size());
    }

    private static <T> List<T> immutableCopy(List<T> values) {
        return values != null ? List.copyOf(values) : List.of();
    }
}
