package com.pgl.flightreservation.flight;

import java.util.List;
import java.util.stream.IntStream;

/**
 * Uniform cabin layout shared by all flights (ADR-07): rows {@code 1-20}, columns {@code A-F}.
 */
public final class CabinLayout {

    public static final List<Integer> ROWS = IntStream.rangeClosed(1, 20).boxed().toList();
    public static final List<String> COLUMNS = List.of("A", "B", "C", "D", "E", "F");
    public static final int SEAT_COUNT = ROWS.size() * COLUMNS.size();

    private CabinLayout() {
    }
}
