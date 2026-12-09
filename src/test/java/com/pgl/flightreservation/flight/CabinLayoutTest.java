package com.pgl.flightreservation.flight;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CabinLayoutTest {

    private static final Pattern SEAT_NUMBER = Pattern.compile(CabinLayout.SEAT_NUMBER_REGEX);

    @Test
    void seatNumberRegexMatchesEverySeatOfTheLayout() {
        List<String> allSeats = CabinLayout.ROWS.stream()
                .flatMap(row -> CabinLayout.COLUMNS.stream().map(column -> row + column))
                .toList();

        assertThat(allSeats).hasSize(CabinLayout.SEAT_COUNT).hasSize(120)
                .allMatch(seat -> SEAT_NUMBER.matcher(seat).matches());
    }

    @Test
    void seatNumberRegexMatchesOnlySeatsOfTheLayout() {
        long matchingCandidates = IntStream.rangeClosed(0, 99)
                .boxed()
                .flatMap(row -> "ABCDEFGHZ".chars().mapToObj(column -> row + Character.toString(column)))
                .filter(seat -> SEAT_NUMBER.matcher(seat).matches())
                .count();

        assertThat(matchingCandidates).isEqualTo(CabinLayout.SEAT_COUNT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0A", "21A", "1G", "01A", "12a", "A1", "12", "", " 1A", "1AA", "100A"})
    void seatNumberRegexRejectsSeatsOutsideTheLayout(String seatNumber) {
        assertThat(SEAT_NUMBER.matcher(seatNumber).matches()).isFalse();
    }

    @Test
    void sortsSeatsNumericallyByRowAndThenByColumn() {
        List<String> seats = List.of("10A", "2F", "20F", "1A", "2A", "12B", "1F", "10B");

        assertThat(seats.stream().sorted(CabinLayout.SEAT_NUMBER_ORDER).toList())
                .containsExactly("1A", "1F", "2A", "2F", "10A", "10B", "12B", "20F");
    }
}
