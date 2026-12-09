package com.pgl.flightreservation.flight.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.pgl.flightreservation.flight.TripType;
import org.junit.jupiter.api.Test;

class FlightResponseTest {

    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2027, 6, 20, 8, 30);

    @Test
    void defensivelyCopiesReservedSeatsIntoImmutableList() {
        List<String> seats = new ArrayList<>(List.of("2A", "12B"));

        FlightResponse response = response(seats);
        seats.add("20F");

        assertThat(response.reservedSeats()).containsExactly("2A", "12B");
        assertThatThrownBy(() -> response.reservedSeats().add("1A"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void replacesNullReservedSeatsWithEmptyList() {
        assertThat(response(null).reservedSeats()).isEmpty();
    }

    private static FlightResponse response(List<String> reservedSeats) {
        return new FlightResponse(1L, "LO381", "Warsaw (WAW)", "London (LHR)", DEPARTURE, null, 165,
                TripType.ONE_WAY, false, reservedSeats);
    }
}
