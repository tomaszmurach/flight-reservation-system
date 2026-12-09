package com.pgl.flightreservation.flight;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Uniform cabin layout shared by all flights (ADR-07): rows {@code 1-20}, columns {@code A-F}.
 */
public final class CabinLayout {

    public static final List<Integer> ROWS = IntStream.rangeClosed(1, 20).boxed().toList();
    public static final List<String> COLUMNS = List.of("A", "B", "C", "D", "E", "F");
    public static final int SEAT_COUNT = ROWS.size() * COLUMNS.size();

    /**
     * Matches exactly the seats of the layout: a row number {@code 1-20} without leading zeros followed by a
     * column letter {@code A-F}. Expects an already normalized (trimmed, upper-cased) value.
     */
    public static final String SEAT_NUMBER_REGEX = "^([1-9]|1[0-9]|20)[A-F]$";

    /**
     * Natural seat order: numerically by row, then alphabetically by column ({@code 2A} before {@code 10A}).
     * Defined for seat numbers matching {@link #SEAT_NUMBER_REGEX}.
     */
    public static final Comparator<String> SEAT_NUMBER_ORDER = Comparator
            .comparingInt(CabinLayout::rowOf)
            .thenComparing(CabinLayout::columnOf);

    private CabinLayout() {
    }

    private static int rowOf(String seatNumber) {
        return Integer.parseInt(seatNumber, 0, seatNumber.length() - 1, 10);
    }

    private static char columnOf(String seatNumber) {
        return seatNumber.charAt(seatNumber.length() - 1);
    }
}
