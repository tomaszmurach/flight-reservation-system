package com.pgl.flightreservation.flight.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class FlightSeatsResponseTest {

    @Test
    void ofComputesAvailableSeatsAndCopiesReservedSeats() {
        List<String> seats = new ArrayList<>(List.of("2A", "12B"));

        FlightSeatsResponse response = FlightSeatsResponse.of(seats);
        seats.add("20F");

        assertThat(response.rows()).hasSize(20).startsWith(1).endsWith(20);
        assertThat(response.columns()).containsExactly("A", "B", "C", "D", "E", "F");
        assertThat(response.reservedSeats()).containsExactly("2A", "12B");
        assertThat(response.availableSeatsCount()).isEqualTo(118);
    }

    @Test
    void ofTreatsNullReservedSeatsAsEmpty() {
        FlightSeatsResponse response = FlightSeatsResponse.of(null);

        assertThat(response.reservedSeats()).isEmpty();
        assertThat(response.availableSeatsCount()).isEqualTo(120);
    }

    @Test
    void canonicalConstructorReturnsImmutableCopiesAndReplacesNullsWithEmptyLists() {
        List<Integer> rows = new ArrayList<>(List.of(1, 2));
        List<String> columns = new ArrayList<>(List.of("A", "B"));

        FlightSeatsResponse response = new FlightSeatsResponse(rows, columns, null, 4);
        rows.add(3);
        columns.add("C");

        assertThat(response.rows()).containsExactly(1, 2);
        assertThat(response.columns()).containsExactly("A", "B");
        assertThat(response.reservedSeats()).isEmpty();
        assertThatThrownBy(() -> response.rows().add(4)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> response.columns().add("D")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> response.reservedSeats().add("1A"))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
